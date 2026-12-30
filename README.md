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
- **Classic and Aurora** — open Settings → Audio & Sound → Sound enhancement. Tap a tab to switch playback, or use the tabs in the Now Playing quality dialog. Each method keeps its own settings. The 30 ms transition blends independent outputs without feeding one method into the other. Existing installs stay on Classic until Aurora is selected.
- **Aurora** — starts at 55% with Preserve volume on. The recording guides bass, low-mid cuts, presence, stereo width, attack and harmonic synthesis. Eight bands detect steady hiss while protecting decays. Hiss reduction is independent of intensity. Low-volume bass uses the Android media volume index as a rough guide. A stereo-linked 4× peak detector and 4 ms look-ahead ramp protect the final output.
- **Aurora 2.0** — select Aurora, then switch between 1.0 and 2.0. Each remembers its tuning. Existing profiles open in 1.0. Start with **Adaptive** for everyday playback, **Reference** for lighter processing, **Immersive** for width, **Studio** for vocals, **Restore** for hiss and missing treble, or **Impact** for bass and percussion. Editing a preset creates a **Custom** tuning. Save it as a named profile before trying another preset.
- **Aurora 2.0 controls** — Separation adjusts competing frequency bands. De-essing softens sharp highs. Virtual bass adds an octave above deep bass, and Crossfeed blends some left and right audio for hard-panned recordings. Both start off. Volume matching measures the signal after EQ and limits gain recovery near peaks. Live analysis shows estimates during playback. Harmonic synthesis cannot recover the exact missing audio or isolate individual instruments.
- **Remember headphone correction** — during Aurora 2.0 playback on Android 13 or later, enable this switch for a recognized output and choose its correction. Sonora matches the Android output type and product name, so identical labels share a correction. The mapping stays on this device and overrides the profile while connected. Manual correction works on all supported versions.
- **Aurora tuning** — choose the sound signature of your headphones to apply a general correction. For a more precise fit, use the 10-band graphic or four-band parametric EQ. The graph shows the combined static EQ and correction at 48 kHz, with preamp trim listed separately. Auto preamp allows extra headroom for boosts and can lower volume. Save up to 12 named profiles, included with settings backups.
- **Classic adaptive sound enhancer** — choose **Full sound** for bass, vocal presence and a wider stereo image, **Detail restoration** for subtle upper harmonics on dull recordings, or **Combined** for both. Adjust intensity and fine tuning independently of the equalizer. Fresh installs start with **Detail restoration** at 85%, noise reduction on and Preserve volume off. Upgrades keep saved settings. Older installs without saved audio settings start with **Off**. The former adaptive switch maps to Combined when enabled.
- **Classic equalizer** — Clarity, Vocals, Bass boost and Old recordings presets with independent strength, bass and clarity controls. Old recordings also includes rumble cut, treble lift and a quiet hiss gate.
- **Listening tip** — try Full sound at 55% with EQ off. Leave **Preserve volume** on for a close comparison, or turn it off for up to 1.5 dB of extra loudness when peaks allow. Enable adaptive noise reduction for steady hiss. **Compare with original** temporarily plays the unprocessed signal at a similar level and resets when you leave settings.
- Effects run locally on decoded mono and stereo PCM (16/24/32-bit integer or float), with stereo-linked peak limiting. High-resolution playback keeps Media3’s float output path. Multichannel and encoded passthrough bypass processing. Harmonic synthesis approximates missing treble and cannot recover lost source data or isolate individual instruments.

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

The APKs in the project root are named `Sonora-v<versionName>-debug.apk` and `Sonora-v<versionName>-release.apk`. Debug builds and tests work without release credentials. Release builds require a dedicated keystore and fail if its configuration is missing.

### Release signing

Keep keystores outside the checkout. Supply credentials through environment variables or your user-level `~/.gradle/gradle.properties`. Never add signing credentials to the repository.

| Environment variable | Gradle property |
| --- | --- |
| `SONORA_KEYSTORE_PATH` | `sonora.keystorePath` |
| `SONORA_KEYSTORE_PASSWORD` | `sonora.keystorePassword` |
| `SONORA_KEY_ALIAS` | `sonora.keyAlias` |
| `SONORA_KEY_PASSWORD` | `sonora.keyPassword` |
| `SONORA_PREVIOUS_KEYSTORE_PATH` | `sonora.previousKeystorePath` |
| `SONORA_PREVIOUS_KEYSTORE_PASSWORD` | `sonora.previousKeystorePassword` |

For **official GitHub APKs**, set all six values. The previous keystore contains the single original signing key and uses the same password for the key and store. Run `./gradlew :app:assembleRelease` and distribute the versioned **project-root APK**. Gradle uses Android SDK `apksigner` to create proof of rotation from the previous certificate to the release certificate. Official builds since v1.13.1 use the release key on Android 13+ (API 33+) and the previous signature on Android 8–12L (API 26–32). Keep both keys for future releases.

**Earlier v1.13.0 rotated test APK on Android 9–12L** — this build used the release key from API 28. Android may reject a standard update signed by the previous key. Back up your data before attempting migration. For these devices, build a separate compatibility APK with both keys and `./gradlew :app:assembleRelease -Psonora.rotationMinSdkVersion=28`. Save the project-root APK separately because the filename is shared. Verify the signer at the device API level and test an in-place update with the specific test APK. Continue using the API 28 override for subsequent updates on those devices. Keep the official release threshold at 33.

For a separate distribution without existing installations, omit both previous-key settings to sign with the release key alone. The intermediate APK under `app/build/outputs` also has only the release signature. It lacks the migration history needed by existing users.

Verify the project-root APK before publishing with `apksigner verify --verbose --print-certs` and inspect its signer history with `apksigner lineage --in <apk> --print-certs -v`.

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
