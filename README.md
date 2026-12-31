# Takt

A native Android client for Apple Music, built with Kotlin, Jetpack Compose, Media3, and **Material 3 Expressive** (`com.takt.music`).

## Features

### Library, Playlists & Background Sync
- **Browse & search** — Apple Music charts per storefront (songs, albums, playlists), catalog search, artist pages, album/playlist detail screens, recently played, and your signed-in library (Playlists, Songs, Albums, and Recently Added).
- **Playlist management** — create, edit, and delete Apple Music playlists, reorder playlist tracks interactively, pick custom local playlist covers, pin favorite playlists, add/remove tracks with playlist membership status, and remove songs from your library with confirmation.
- **Library counts & filters** — displays total and offline counts across Playlists, Songs, and Albums alongside **All**, **Downloaded**, and **Not downloaded** filters, Apple Music–style sorting, pull-down search inside Songs, Albums, and playlists, soft-glide jump buttons (top, bottom, current song), and configurable playlist opening behavior.
- **Listening history & persistent sync** — dedicated History screen (Recent & Most Played) plus disk-cached screens that reconcile in the background via a foreground sync service so syncing continues even when Takt is minimized or the screen is locked.

### Playback, Lyrics & Haptics
- **Background playback** — Media3 `MediaSessionService` with media notification and Bluetooth controls, queue management, shuffle, repeat (off / all / one), configurable crossfade, trailing silence/noise skip, fast track switching, and automatic skipping of region-unavailable tracks without stalling.
- **Now Playing & synced lyrics** — fullscreen player with optional artwork-matched gradient background (with slow color animation), customizable progress bar styles and elapsed-track animations, animated time-synced lyrics with distance blur and tap-to-seek, song credits and local file inspector, and quick actions to locate a track in its playlist or add it to your library/playlists.
- **Soft haptic feedback** — subtle tactile feedback on playback controls (play/pause, next/previous) and at the pull-to-refresh threshold across Library and playlists.

### Audio Quality & On-Device Sound Enhancement
- **Flexible quality controls** — independent Streaming and Download quality presets from High Efficiency (HE-AAC 64 kbps) and Standard/High Quality (AAC 128/256 kbps) up to Lossless and Hi-Res Lossless where supported by the device and active session. The Now Playing Audio Quality dialog displays source quality, Android `AudioTrack` output details, and connected audio hardware info.
- **Classic and Aurora** — open Settings → Audio & Sound → Sound enhancement. Tap a tab to switch playback, or use the tabs in the Now Playing quality dialog. Each method keeps its own settings. The 30 ms transition blends independent outputs without feeding one method into the other.
- **Aurora & Aurora 2.0** — adaptive DSP engine with presets (**Adaptive**, **Reference**, **Immersive**, **Studio**, **Restore**, **Impact**), 10-band graphic and 4-band parametric EQ, headphone correction profiles, per-device **Remember headphone correction** on Android 13+, de-essing, virtual bass, crossfeed, volume matching, and up to 12 saved custom profiles included in backups.
- **Classic enhancer & equalizer** — **Full sound**, **Detail restoration**, and **Combined** modes plus Clarity, Vocals, Bass boost, and Old recordings EQ presets, with **Compare with original** at matched loudness.
- Effects run locally on decoded mono and stereo PCM (16/24/32-bit integer or float), with stereo-linked peak limiting. High-resolution playback keeps Media3’s float output path. Multichannel and encoded passthrough bypass processing.

### Offline Downloads & Backup
- **Download recovery** — a lost connection keeps the current song in the queue and shows “Waiting for internet”. After 15 minutes offline, Takt pauses background work to save battery. Reopen Takt or tap Retry in Downloads to continue. If Android restarts the process, Takt restores pending requests for the same account. Interrupted songs can restart from the beginning.
- **Background downloads** — download individual tracks, albums, playlists, or your entire library alongside synced lyrics and cached high-resolution artwork, with compact/full view modes and custom offline artwork lookup.
- **Portable Backup & Restore** — export and import `.zip` archives (`Takt-backup-*.zip`) carrying settings, playlists/overrides, listening history, cached metadata, sessions, and portable offline downloads.

### Material 3 Expressive Design & Personalization
- **Dynamic colors & Expressive styles** — System / Light / Dark themes, Android 12+ wallpaper Dynamic Color, four Material 3 Expressive color styles (**Expressive**, **Tonal**, **Vibrant**, **Monochrome**), and six built-in accent palettes (**Takt**, **Coral**, **Violet**, **Ocean**, **Emerald**, **Amber**).
- **Styled floating chrome** — edge-to-edge scroll-aware miniplayer, floating pill navigation bar, and floating list jump buttons with configurable dynamic theme tint, artwork palette effects (**Fluid**, **Glass**, **Space**, **Depth**), customizable miniplayer buttons, and optional contour outline.
- **Organized Settings & localization** — clean categorized Settings hub (**Account & Region**, **Appearance & Colors**, **Audio & Sound**, **Library & Playlists**, **Backup & Restore**, **Updates & About**), 3 switchable adaptive app icons (**Takt Light**, **Takt Dark**, **Velora**), storefront override picker, and localization in **English**, **Russian**, **French**, and **Korean**.

### In-App Updates
- Checks `PatheticNeatness/Takt` GitHub Releases automatically on launch (configurable) or manually from **Settings → Updates & About**, with one-tap download, SHA-256 verification, and Android package installation.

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

The APKs in the project root are named `Takt-v<versionName>-debug.apk` and `Takt-v<versionName>-release.apk`. Debug builds and tests work without release credentials. Release builds require a dedicated keystore and fail if its configuration is missing.

### Release signing

Keep keystores outside the checkout. Supply credentials through environment variables or your user-level `~/.gradle/gradle.properties`. Never add signing credentials to the repository.

| Environment variable | Gradle property |
| --- | --- |
| `TAKT_KEYSTORE_PATH` | `takt.keystorePath` |
| `TAKT_KEYSTORE_PASSWORD` | `takt.keystorePassword` |
| `TAKT_KEY_ALIAS` | `takt.keyAlias` |
| `TAKT_KEY_PASSWORD` | `takt.keyPassword` |
| `TAKT_PREVIOUS_KEYSTORE_PATH` | `takt.previousKeystorePath` |
| `TAKT_PREVIOUS_KEYSTORE_PASSWORD` | `takt.previousKeystorePassword` |

For **official GitHub APKs** with key rotation, set both the current and previous keystore properties and run `./gradlew :app:assembleRelease` to produce the versioned project-root APK (`Takt-v<versionName>-release.apk`). For fresh installs without an older signing lineage, omit both previous-key settings to sign with the release key alone.

Verify the project-root APK before publishing with `apksigner verify --verbose --print-certs`.

## Project Structure

- `app/src/main/java/com/takt/music/api/` — Apple Music API client and response models
- `app/src/main/java/com/takt/music/auth/` — WebView sign-in flow and encrypted session storage
- `app/src/main/java/com/takt/music/core/` — Shared domain models, sorting, audio quality metadata, app icons, and preferences
- `app/src/main/java/com/takt/music/data/` — Repository, atomic JSON disk cache, playlist overrides, backup/restore, listening history, and background sync
- `app/src/main/java/com/takt/music/download/` — Offline download queue, foreground service, and backed-up download index
- `app/src/main/java/com/takt/music/lyrics/` — Time-synced TTML / LRCLIB lyrics loader and offline cache
- `app/src/main/java/com/takt/music/playback/` — Media3 `PlaybackService`, `PlaybackCoordinator`, crossfade/tail detection, and `SoundEnhancementProcessor` / Aurora DSP
- `app/src/main/java/com/takt/music/ui/` — Jetpack Compose Material 3 Expressive screens, theme engine, haptics, and localization
- `app/src/main/java/com/takt/music/update/` — GitHub Releases update checker and installer
- `app/src/test/java/com/takt/music/` — JVM unit tests
