# Sonora

A native Android client for Apple Music, built with Kotlin, Jetpack Compose, Media3, and **Material 3 Expressive** (`com.sonora.music`).

## Features

### Library, Playlists & Background Sync
- **Browse & search** — Apple Music charts per storefront (songs, albums, playlists), catalog search, artist pages, album/playlist detail screens, recently played, and your signed-in library (Playlists, Songs, Albums, and Recently Added).
- **Playlist management** — create, edit, and delete Apple Music playlists, pick custom local playlist covers, pin favorite playlists, add/remove tracks, and remove songs from your library with confirmation.
- **Library Songs counts & filters** — displays total and offline song counts alongside **All**, **Downloaded**, and **Not downloaded** filters, Apple Music–style sorting, pull-down search inside Songs and playlists, and configurable playlist opening behavior (open on currently playing track, last position, or top).
- **Persistent caching & background-safe sync** — screens render immediately from disk cache, silently reconcile changes in the background, and show the latest synchronization date on Playlists, Songs, and individual playlists. Manual pull-to-refresh and top-bar sync run via an application-scoped foreground service with an inline progress bar and quiet notification so syncing keeps going even when Sonora is minimized or the screen is locked.

### Playback, Lyrics & Haptics
- **Background playback** — Media3 `MediaSessionService` with media notification and Bluetooth controls, queue management, shuffle, repeat (off / all / one), fast track switching, and automatic skipping of region-unavailable tracks without stalling.
- **Now Playing & synced lyrics** — fullscreen player with optional artwork-matched gradient background (with slow color animation), customizable progress bar styles (Slider, Linear, Wavy, Bold, Segmented, Dotted), animated time-synced lyrics with distance blur and tap-to-seek, song credits and local file inspector, and quick actions to locate a track in its playlist or add it to your library/playlists.
- **Soft haptic feedback** — subtle tactile feedback on play/pause controls and at the pull-to-refresh threshold across Library and playlists.

### Audio Quality & On-Device Sound Enhancement
- **Flexible quality controls** — independent Streaming and Download quality presets from High Efficiency (HE-AAC 64 kbps) and Standard/High Quality (AAC 128/256 kbps) up to Lossless and Hi-Res Lossless where supported by the device and active session. The Now Playing Audio Quality dialog displays both source quality and Android `AudioTrack` output details.
- **Adaptive sound enhancer** — one-tap on-device restoration for 16-bit mono/stereo playback combining adaptive high-frequency harmonic reconstruction (strongest on older or rolled-off tracks, subtle on bright modern masters), noise-floor gating, gentle stereo stage widening above 240 Hz, and subtle mastering polish.
- **Equalizer & tone shaping** — optional presets (**Clarity**, **Vocals**, **Bass boost**, **Old recordings** with independent rumble cut, treble lift, and quiet hiss reduction), signed bass/clarity sliders, effect strength blending, automatic headroom, stereo-linked peak limiting, 30 ms live crossfades, and a level-matched **Compare with original** A/B toggle. High-resolution PCM uses Media3's floating-point output and bypasses 16-bit effects automatically.

### Offline Downloads
- **Background downloads** — download individual tracks, albums, playlists, or your entire library in the background alongside synced lyrics and cached high-resolution artwork.
- **Offline management** — per-track download progress, optional quality badges, **Try higher quality** upgrades that preserve existing copies until replacements succeed, resilient backup storage for the downloads index, and custom offline artwork lookup.

### Material 3 Expressive Design & Personalization
- **Dynamic colors & Expressive styles** — System / Light / Dark themes, Android 12+ wallpaper Dynamic Color, four Material 3 Expressive color styles (**Expressive**, **Tonal**, **Vibrant**, **Monochrome**), and six built-in accent palettes when wallpaper color is off.
- **Tinted floating chrome** — edge-to-edge scroll-aware miniplayer and floating pill navigation bar with an optional dynamic color tint toggle and `0%–100%` intensity slider with live preview.
- **Organized Settings & localization** — clean categorized Settings hub (**Account & Region**, **Appearance & Colors**, **Audio & Sound**, **Library & Playlists**, **Updates & About**), 7 switchable app icons, storefront override picker, and localization in **English**, **Russian**, **French**, and **Korean**.

### In-App Updates
- Checks `PatheticNeatness/Sonora` GitHub Releases automatically on launch (configurable) or manually from **Settings → Updates & About**, with one-tap download, verification, and Android package installation.

## Build & Test

Requirements: **JDK 21** and the **Android SDK** (compile SDK `37.1`, min SDK `26` / Android 8.0+).

```powershell
$env:JAVA_HOME = 'C:\devtools\jdk21'
$env:ANDROID_HOME = 'C:\devtools\android-sdk'

# Run JVM unit tests
.\gradlew.bat :app:testDebugUnitTest

# Build debug APK
.\gradlew.bat :app:assembleDebug

# Build minified release APK
.\gradlew.bat :app:assembleRelease
```

APK outputs are also copied to the project root as `Sonora-v<versionName>-debug.apk` and `Sonora-v<versionName>-release.apk`. Release signing uses a custom keystore when configured via `sonora.keystorePath` / `SONORA_KEYSTORE_PATH` (plus password and key alias properties/env vars), falling back to the debug key for local sideload builds.

## Project Structure

- `app/src/main/java/com/sonora/music/api/` — Apple Music API client and response models
- `app/src/main/java/com/sonora/music/auth/` — WebView sign-in flow and encrypted session storage
- `app/src/main/java/com/sonora/music/core/` — Shared domain models, sorting, audio quality metadata, and preferences
- `app/src/main/java/com/sonora/music/data/` — Repository, atomic JSON disk cache, playlist overrides, and background `SyncCoordinator` / `SyncForegroundService`
- `app/src/main/java/com/sonora/music/download/` — Offline download queue, foreground service, and backed-up download index
- `app/src/main/java/com/sonora/music/lyrics/` — Time-synced TTML / LRCLIB lyrics loader and offline cache
- `app/src/main/java/com/sonora/music/playback/` — Media3 `PlaybackService`, `PlaybackCoordinator`, region availability checks, and `SoundEnhancementProcessor`
- `app/src/main/java/com/sonora/music/ui/` — Jetpack Compose Material 3 Expressive screens, theme engine, haptics, and localization
- `app/src/main/java/com/sonora/music/update/` — GitHub Releases update checker and installer
- `app/src/test/java/com/sonora/music/` — JVM unit tests
