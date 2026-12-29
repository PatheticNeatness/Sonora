# Sonora

A native Android client for Apple Music, built with Kotlin, Jetpack Compose and **Material 3 Expressive**. Package: `com.sonora.music`.

## What it does

- **Web Apple ID sign-in** — no Apple Developer account or MusicKit key needed for catalog playback; a separate optional native sign-in in Settings unlocks FairPlay lossless. A WebView opens `https://music.apple.com/us/login`; Sonora waits for Apple's `media-user-token` cookie and scrapes the public `AMPWebPlay` developer JWT from the web player bundle. Passwords never touch the app. The session is stored AES-GCM encrypted with an Android Keystore key.
- **Full-length streaming** — Apple's `enhancedHls` audio is FairPlay/PlayReady/Widevine SAMPLE-AES. On Android, Sonora uses the device's Widevine CDM through Media3: playlists are rewritten locally, the zero KIDs in the init segment's `tenc` boxes are patched from each Widevine PSSH, the prefetch (intro) and content key blocks are split into two local playlists, and the license request is wrapped in Apple's `acquireWebPlaybackLicense` JSON envelope with the MusicKit playback headers. The CDM starts in **Widevine L3** (audio only needs L3, and this avoids the L1 device-provisioning HTTP 400/401 failures reported on many Android devices), falling back to the default security level when L3 is not exposed. If Apple still refuses a stream, playback falls back to the public preview clip and says so.
- **Offline downloads & lyrics** — saves tracks alongside synced song lyrics (`lyrics.json`), with one-tap **Download entire playlist / album** and live batch progress. A new protected download must obtain every required offline license, including the intro when present. On failure, Downloads shows a retry action, discards the incomplete copy and keeps any previous preview. Signed-out preview downloads remain separate.
- **Lyrics & Now Playing menu** — time-synced Apple Music TTML lyrics (with LRCLIB fallback) accessible right from Now Playing with auto-scroll and tap-to-seek, plus a Now Playing 3-dots menu to jump straight to the song in its playlist, add to library, add to a playlist, or download.
- **Library & playlist management** — create new Apple Music playlists, edit playlist names/descriptions, set local custom playlist covers from your gallery, add or remove tracks, and remove/hide playlists right from Library and playlist pages.
- **Browse, search, library** — Apple Music charts per storefront (songs, albums, playlists), search across songs/albums/playlists/artists, artist pages with top songs, playlist and album detail pages (playlist tracks paged in chunks of Apple's maximum 100), and your signed-in library (playlists, songs, albums) and recently played. Charts, library tabs and release pages use timed in-memory caches keyed by storefront/account, paint cached content immediately, resync silently every 5 minutes, and support top **pull-to-refresh** plus one-tap **top-bar sync**. Library playlists with no artwork are backfilled from their first track's album cover.
- **Playback & audio quality** — background playback via Media3 `MediaSessionService` with media notification & Bluetooth next/previous controls, queue, shuffle, repeat off/all/one, mini player on every screen with live loading/download progress, and a fullscreen Now Playing screen with an optional Apple Music-style **artwork-matched gradient backdrop** (with optional slow color animation). Independent **Streaming quality** and **Download quality** settings support High Efficiency (HE-AAC 64 kbps), Standard (AAC 128 kbps), High Quality (AAC 256 kbps), Lossless (ALAC up to 24-bit/48 kHz), and Hi-Res Lossless (ALAC up to 24-bit/192 kHz); Lossless tiers are automatically gated on devices without a hardware/platform ALAC decoder for Widevine DRM. Subtle live codec, bitrate, and sample rate info is displayed in the player.
- **Native FairPlay lossless** — **Settings → Account → Native FairPlay lossless** signs in directly to Apple's native endpoints (Apple ID + 2FA) through a bundled, unprivileged pure-Go helper (`amcore-hiro-go`, AGPL-3.0; source in `native-helper/`). The sign-in fields support Android autofill, and the 2FA dialog uses a numeric code field with a **Resend verification code** action. The helper performs native device provisioning and Apple's FairPlay ALAC key exchange, decrypts the ALAC stream, and feeds Sonora's existing on-device FLAC/WAV transcoder for streaming and offline downloads. Online native streams are **progressive**: the helper pipes decrypted audio to the transcoder, and playback starts while the rest is still downloading/transcoding into the cache file. It runs without root, hooks, or the Apple Music app, uses one authorized device slot on the Apple Music account, and is separate from Sonora's normal web session. If it is unavailable or fails before playback begins, Sonora falls back to the existing Widevine/AAC path and reports the reason.
- **Fast track switching** — choosing another song stops the previous playback immediately, cancels its in-flight resolve/stream work, and shows the new song's loading/downloading progress in the mini player and Now Playing controls.
- **In-app GitHub updates** — checks `PatheticNeatness/Sonora` GitHub Releases automatically on launch and manually from **Settings → Updates**. Tap **Install update** once to download, verify and submit the release to Android. If Android asks for permission, allow installs from Sonora and return to continue. Confirm any system prompt. Checking alone never starts an installation. The interaction follows [Expressive Weather by visiuun](https://github.com/visiuun/expressive-weather) with a Sonora-specific implementation.
- **Material 3 Expressive UI** — `MaterialExpressiveTheme`, an edge-to-edge floating Expressive-Weather-style pill navigation bar (selected destination expands with its label, others stay as icons) that overlays scrolling lists, hides during scroll, and springs back quickly when scrolling settles, Material Shapes, expressive motion, dynamic color (Android 12+), System/Light/Dark theme with adaptive status/navigation bar contrast, a clean storefront picker dialog, and an original coral-to-violet-to-cyan gradient adaptive launcher icon.

## Sound and downloads in v1.11.0

- **Settings → Sound enhancement** adjusts 16-bit mono and stereo playback. Start with Clarity for dull recordings, Vocals for speech, or Bass boost for headphones that lack bass. Lower the strength to blend in the original. The bass and clarity sliders can cut or boost the selected curve. Automatic headroom lowers the level to protect peaks. Compare the original at a similar volume before adjusting your device volume.
- **Old recordings** has independent rumble, treble and hiss controls. Hiss reduction softens quiet high frequencies, which can also soften delicate details. Leave it off on clean recordings.
- **Now Playing → Audio quality** distinguishes the source from the Android AudioTrack format. When the decoder delivers high-resolution PCM, Media3 uses floating-point output and skips the 16-bit effects. The final output of Android, a Bluetooth codec or an external DAC can differ.
- **Downloads → ⋮ → Try higher quality** uses your download settings. A complete copy stays in place unless a better one succeeds. Sonora keeps a local backup of the downloads index. If both copies fail, streaming remains available and Downloads offers a retry.
- Removing a song from your Apple Music library requires confirmation. Local downloads stay on the device. Web sign-out clears cookies and web storage. When signed into both sessions, you can sign out of both at once.

## Build

Requirements: JDK 21 and the Android SDK (compile SDK 37.1). The project uses the Gradle wrapper.

```powershell
$env:JAVA_HOME = 'C:\devtools\jdk21'
$env:ANDROID_HOME = 'C:\devtools\android-sdk'

# Debug APK
.\gradlew.bat :app:assembleDebug

# Minified release APK (signed with the debug key for easy sideloading;
# replace the signingConfig in app/build.gradle.kts for store distribution)
.\gradlew.bat :app:assembleRelease

# Unit tests (playlist rewriting, DRM helpers, parsing, mappings)
.\gradlew.bat :app:testDebugUnitTest
```

Outputs (also copied to the project root with versioned names):

- `app/build/outputs/apk/debug/app-debug.apk` → `Sonora-v<versionName>-debug.apk`
- `app/build/outputs/apk/release/app-release.apk` → `Sonora-v<versionName>-release.apk`

Minimum Android version: 8.0 (API 26). Target SDK 37 (Android 16+); edge-to-edge is enabled.

## Using it

1. Install either APK and open Sonora.
2. Without signing in you can browse charts for any storefront, search, play preview clips, and save preview clips offline.
3. Tap **Sign in with Apple ID**, sign in on Apple's page in the WebView, and wait for the session verification. With an Apple Music subscription, full streaming, your library, recently played, and full offline downloads are unlocked.
4. Change storefronts in **Settings**; the choice overrides the account storefront for charts, search and catalog pages.

### Cloud icon on a download

On older downloads, the cloud means the audio is on this device, but playback still needs an online license check. Connect to the internet and press **Play** to listen. Playing online does not save an offline license.

While signed in with missing licenses, Sonora schedules a license-only check every six hours. Android runs it when connected and may defer it to conserve battery.

Open **Downloads → ⋮ → Fix licenses** to re-download cloud-marked songs, or use the same action on a playlist or its Library row. A playlist repair includes all its saved tracks, even during a search. For one track use **⋮ → Fix license**. Repairs can use mobile data and temporarily need room for two copies. Progress appears beside songs, in Downloads and in a quiet notification. You can leave the app. Offline requests wait for internet.

Repairs and new downloads start at your configured download quality, retry temporary connection failures twice and try lower qualities in descending order when a license is unavailable. Protected downloads must restore each required license and have remaining playback time. The previous copy stays in place until the replacement succeeds. If no quality can be licensed, a new download fails and an existing cloud-marked copy remains available online.

To hide the numbers beside playlist songs, turn off **Playlist track numbers** in Settings. Album and chart numbering stays unchanged.

## Known limits

- Lossless playback works either through the bundled native FairPlay helper (requires separate native sign-in and a lossless-capable Apple Music subscription) or through the device's Widevine CDM with on-device transcoding. Without the native helper, devices with a very old or broken Widevine implementation may only get preview playback; Sonora shows the reason and falls back automatically.
- Full-track Widevine playback, library endpoints, and full offline licensing require a real Apple Music account and therefore could not be end-to-end verified on the test emulator without credentials. The live native FairPlay leg (real Apple ID login/2FA, resend, ALAC key exchange, real-track download/transcode) likewise requires a real Apple Music account on a device; helper packaging/execution, sign-in error handling, fallback paths, incremental streaming transcode, growing-file Media3 extraction, and fallback paths were verified on an Android 16 x86_64 emulator. Signed-out browsing/search/preview playback, offline preview downloads, release-build minification, the layered navigation, the scroll-aware floating navigation bar, and the web sign-in page (including opening Apple's Apple ID flow) were verified on an Android 16 x86_64 emulator.
- Offline preview downloads store a single audio file named `preview.m4a`; the actual bytes are whatever Apple's preview URL serves (an AAC/M4A clip).
- Release builds are currently debug-signed for sideloading.

## Source map

- `app/src/main/java/com/sonora/music/auth/` — WebView session token handling, encrypted session store
- `app/src/main/java/com/sonora/music/api/` — Apple Music API client and DTOs
- `app/src/main/java/com/sonora/music/data/MusicRepository.kt` — home/search/charts/library/release loading and caching
- `app/src/main/java/com/sonora/music/playback/` — Widevine CDM wrapper, license callback, HLS rewriting, Media3 service, playback coordinator
- `app/src/main/java/com/sonora/music/download/DownloadRepository.kt` — offline queue, full-track download + licenses, preview fallback
- `app/src/main/java/com/sonora/music/fairplay/NativeFairPlay.kt` — bridge to the bundled native FairPlay helper (sign-in, 2FA/resend, ALAC download and progressive streaming)
- `app/src/main/java/com/sonora/music/playback/ProgressiveDataSource.kt` — Media3 DataSource that reads the growing transcoded cache file until the native stream finishes
- `app/src/main/java/com/sonora/music/transcode/LosslessTranscoder.kt` — on-device ALAC→FLAC/WAV transcoder (including incremental streaming output and playable-ready notification)
- `native-helper/` — AGPL-3.0 source for the bundled `amcore-hiro-go` helper and rebuild instructions
- `app/src/main/java/com/sonora/music/update/UpdateChecker.kt` — GitHub Releases update checker and APK downloader/installer
- `app/src/main/java/com/sonora/music/ui/` — Compose Material 3 Expressive screens and theme
- `app/src/test/java/com/sonora/music/PlaybackLogicTest.kt` — JVM unit tests
- `app/src/androidTest/java/com/sonora/music/TranscodeInstrumentedTest.kt` — on-device decoder/transcoder tests, including progressive FLAC/WAV streaming and growing-file DataSource checks
