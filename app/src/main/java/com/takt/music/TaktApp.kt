package com.takt.music

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import com.takt.music.api.AppleMusicApi
import com.takt.music.auth.AppleAuthManager
import com.takt.music.auth.SessionStore
import com.takt.music.core.AppPrefs
import com.takt.music.data.BackupManager
import com.takt.music.data.ListeningHistoryStore
import com.takt.music.data.MusicDiskCache
import com.takt.music.data.MusicRepository
import com.takt.music.data.PlaylistOverridesStore
import com.takt.music.data.SyncCoordinator
import com.takt.music.download.DownloadRepository
import com.takt.music.fairplay.NativeFairPlay
import com.takt.music.lyrics.LyricsRepository
import com.takt.music.playback.AppleHlsResolver
import com.takt.music.playback.PlaybackCoordinator
import com.takt.music.playback.RegionAvailabilityChecker
import com.takt.music.update.UpdateChecker
import okhttp3.OkHttpClient
import okio.Path.Companion.toPath
import java.io.File
import java.util.concurrent.TimeUnit

class AppContainer(application: Application) {
    val prefs = AppPrefs(application)
    val sessionStore = SessionStore(application)
    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
    val authManager = AppleAuthManager(sessionStore, httpClient)
    val api = AppleMusicApi(httpClient, sessionStore, authManager)
    val playlistOverrides = PlaylistOverridesStore(application)
    val musicDiskCache = MusicDiskCache(File(application.filesDir, "music_cache"))
    val lyrics = LyricsRepository(api, httpClient, sessionStore, prefs)
    val nativeFairPlay = NativeFairPlay(application)
    val hls = AppleHlsResolver(application, api, httpClient, sessionStore, prefs, authManager, nativeFairPlay)
    val regionAvailability = RegionAvailabilityChecker(hls, sessionStore, authManager, httpClient, musicDiskCache)
    val repo = MusicRepository(api, sessionStore, prefs, playlistOverrides, musicDiskCache, regionAvailability)
    val sync = SyncCoordinator(application, repo, prefs)
    val downloads = DownloadRepository(application, httpClient, api, sessionStore, authManager, hls, prefs, lyrics, repo)
    val listeningHistory = ListeningHistoryStore(application)
    val backup = BackupManager(application, prefs, sessionStore, playlistOverrides, musicDiskCache, repo, downloads, listeningHistory)
    val playback = PlaybackCoordinator(application, sessionStore, hls, downloads, prefs, listeningHistory)
    val updater = UpdateChecker(application, httpClient)
}

class TaktApp : Application(), SingletonImageLoader.Factory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        // Store decoded/fetched artwork under persistent filesDir instead of cacheDir so
        // successfully downloaded high-res fullscreen covers are not evicted by OS cache cleanup.
        val diskCache = DiskCache.Builder()
            .directory(File(context.filesDir, "image_cache").absolutePath.toPath())
            .maxSizeBytes(512L * 1024L * 1024L)
            .build()
        return ImageLoader.Builder(context)
            .diskCache(diskCache)
            .build()
    }
}
