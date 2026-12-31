package com.sonora.music.core

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class DynamicColorStyle { EXPRESSIVE, TONAL, VIBRANT, MONOCHROME }

enum class ChromeBarTintMode { DEFAULT, THEME, ARTWORK }

enum class ChromeBarEffect {
    FLUID,
    GLASS,
    COSMOS,
    DEPTH,
    ;

    val isTranslucent: Boolean
        get() = this == GLASS || this == COSMOS
}

enum class MiniPlayerButton {
    PREVIOUS,
    PLAY_PAUSE,
    NEXT,
    FAVORITE,
    SHUFFLE,
    REPEAT,
}

val DEFAULT_MINI_PLAYER_BUTTONS: List<MiniPlayerButton> = listOf(
    MiniPlayerButton.PLAY_PAUSE,
    MiniPlayerButton.NEXT,
    MiniPlayerButton.FAVORITE,
)

const val MAX_MINI_PLAYER_BUTTONS: Int = 4
const val MAX_CROSSFADE_SECONDS: Int = 12

internal fun normalizeMiniPlayerButtons(buttons: List<MiniPlayerButton>): List<MiniPlayerButton> =
    buttons.distinct().take(MAX_MINI_PLAYER_BUTTONS).ifEmpty { DEFAULT_MINI_PLAYER_BUTTONS }

enum class ExpressiveSeedPalette(val seedArgb: Long) {
    TAKT(0xFFF25C3B),
    CORAL(0xFFE9566D),
    VIOLET(0xFF7B61FF),
    OCEAN(0xFF2E86DE),
    EMERALD(0xFF1F9D75),
    AMBER(0xFFE09F24),
}

enum class SongDownloadFilter { ALL, DOWNLOADED, NOT_DOWNLOADED }

enum class AppLanguage(val tag: String, val nativeName: String) {
    SYSTEM("system", "System"),
    ENGLISH("en", "English"),
    RUSSIAN("ru", "Русский"),
    FRENCH("fr", "Français"),
    KOREAN("ko", "한국어"),
}

enum class PlayerProgressBarStyle(val label: String) {
    SLIDER("Slider"),
    LINEAR("Linear"),
    WAVY("Wavy"),
    BOLD("Bold"),
    SEGMENTED("Segmented"),
    DOTTED("Dotted"),
    WAVEFORM("Waveform"),
    CAPSULE("Capsule"),
    HARMONIC("Harmonic"),
    SPECTRUM("Equalizer"),
}

enum class ProgressBarPassedEffect {
    NONE,
    SHIMMER,
    COLOR_FLOW,
    SPARKLE,
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val dynamicColor: Boolean = true,
    val dynamicColorStyle: DynamicColorStyle = DynamicColorStyle.EXPRESSIVE,
    val expressiveSeedPalette: ExpressiveSeedPalette = ExpressiveSeedPalette.TAKT,
    val chromeBarTintMode: ChromeBarTintMode = ChromeBarTintMode.DEFAULT,
    val chromeDynamicColorEnabled: Boolean = false,
    val chromeDynamicColorPercent: Int = 50,
    val preferredStorefront: String = "",
    val streamingQuality: AudioQuality = AudioQuality.HIGH,
    val downloadQuality: AudioQuality = AudioQuality.HIGH,
    val showDownloadQualityBadge: Boolean = true,
    val nowPlayingArtworkBackground: Boolean = true,
    val nowPlayingAnimateBackground: Boolean = true,
    val miniPlayerArtworkBackground: Boolean = false,
    val miniPlayerArtworkIntensityPercent: Int = 75,
    val miniPlayerAnimateBackground: Boolean = true,
    val bottomBarArtworkBackground: Boolean = false,
    val chromeBarEffect: ChromeBarEffect = ChromeBarEffect.FLUID,
    val miniPlayerOutlineEnabled: Boolean = false,
    val miniPlayerOutlineIntensityPercent: Int = 40,
    val bottomBarOutlineEnabled: Boolean = false,
    val showDownloadsInBottomBar: Boolean = true,
    val showHistoryInBottomBar: Boolean = true,
    val downloadsCompactMode: Boolean = false,
    val miniPlayerButtons: List<MiniPlayerButton> = DEFAULT_MINI_PLAYER_BUTTONS,
    val nowPlayingProgressBarStyle: PlayerProgressBarStyle = PlayerProgressBarStyle.SLIDER,
    val nowPlayingProgressBarPassedEffect: ProgressBarPassedEffect = ProgressBarPassedEffect.NONE,
    val appIcon: AppIconOption = AppIconOption.DEFAULT,
    val checkUpdatesOnStartup: Boolean = true,
    val librarySongSort: SongSortOption = SongSortOption.DEFAULT,
    val playlistTrackSort: SongSortOption = SongSortOption.DEFAULT,
    val playlistStart: PlaylistStart = PlaylistStart.PLAYING,
    val showPlaylistNumbers: Boolean = false,
    val skipTrailingSilenceAndNoise: Boolean = false,
    val crossfadeSeconds: Int = 0,
    val soundEnhancement: SoundEnhancementSettings = SoundEnhancementSettings(adaptive = DEFAULT_ADAPTIVE_SOUND),
    val libraryPlaylistSort: PlaylistSortOption = PlaylistSortOption.RECENTLY_ADDED,
    val libraryAlbumSort: AlbumSortOption = AlbumSortOption.RECENTLY_ADDED,
    val pinnedPlaylistIds: List<String> = emptyList(),
    val recentlyAddedGrid: Boolean = false,
)

@Serializable
data class AppPrefsBackup(
    val themeMode: String = ThemeMode.SYSTEM.name,
    val language: String = AppLanguage.SYSTEM.name,
    val dynamicColor: Boolean = true,
    val dynamicColorStyle: String = DynamicColorStyle.EXPRESSIVE.name,
    val expressiveSeedPalette: String = ExpressiveSeedPalette.TAKT.name,
    val chromeBarTintMode: String = "",
    val chromeDynamicColorEnabled: Boolean = false,
    val chromeDynamicColorPercent: Int = 50,
    val preferredStorefront: String = "",
    val streamingQuality: String = AudioQuality.HIGH.name,
    val downloadQuality: String = AudioQuality.HIGH.name,
    val showDownloadQualityBadge: Boolean = true,
    val nowPlayingArtworkBackground: Boolean = true,
    val nowPlayingAnimateBackground: Boolean = true,
    val miniPlayerArtworkBackground: Boolean = false,
    val miniPlayerArtworkIntensityPercent: Int = 75,
    val miniPlayerAnimateBackground: Boolean = true,
    val bottomBarArtworkBackground: Boolean = false,
    val chromeBarEffect: String = ChromeBarEffect.FLUID.name,
    val miniPlayerOutlineEnabled: Boolean = false,
    val miniPlayerOutlineIntensityPercent: Int = 40,
    val bottomBarOutlineEnabled: Boolean = false,
    val bottomBarOutlineIntensityPercent: Int? = null,
    val showDownloadsInBottomBar: Boolean = true,
    val showHistoryInBottomBar: Boolean = true,
    val downloadsCompactMode: Boolean = false,
    val miniPlayerButtons: List<String> = DEFAULT_MINI_PLAYER_BUTTONS.map { it.name },
    val nowPlayingProgressBarStyle: String = PlayerProgressBarStyle.SLIDER.name,
    val nowPlayingProgressBarPassedEffect: String = ProgressBarPassedEffect.NONE.name,
    val appIcon: String = AppIconOption.DEFAULT.name,
    val checkUpdatesOnStartup: Boolean = true,
    val librarySongSort: String = SongSortOption.DEFAULT.name,
    val playlistTrackSort: String = SongSortOption.DEFAULT.name,
    val playlistStart: String = PlaylistStart.PLAYING.name,
    val showPlaylistNumbers: Boolean = false,
    val skipTrailingSilenceAndNoise: Boolean = false,
    val crossfadeSeconds: Int = 0,
    val soundEnabled: Boolean = false,
    val soundDetailRestoration: Boolean = false,
    val soundAdaptive: AdaptiveSound? = null,
    val aurora: AuroraSettings = AuroraSettings(),
    val soundPreset: String = SoundEnhancementPreset.CLARITY.name,
    val soundBassBoostPercent: Int = 0,
    val soundClarityPercent: Int = 0,
    val soundStrengthPercent: Int = 100,
    val soundRumbleCut: Boolean = true,
    val soundAirLift: Boolean = true,
    val soundHissReduction: Boolean = false,
    val libraryPlaylistSort: String = PlaylistSortOption.RECENTLY_ADDED.name,
    val libraryAlbumSort: String = AlbumSortOption.RECENTLY_ADDED.name,
    val pinnedPlaylistIds: List<String> = emptyList(),
    val recentlyAddedGrid: Boolean = false,
    val recentSearches: List<String> = emptyList(),
    val playlistPositions: Map<String, String> = emptyMap(),
) {
    fun restoredAdaptiveSound() = soundAdaptive?.normalized()
        ?: AdaptiveSound(mode = EnhancementMode.fromLegacy(soundDetailRestoration))
}

class AppPrefs(context: Context) {
    private val appContext: Context = context.applicationContext
    private val prefs: SharedPreferences = appContext.getSharedPreferences("takt_prefs", Context.MODE_PRIVATE)

    init {
        // Persist the choice once. Older versions only saved audio keys after a user edit.
        if (!prefs.contains(KEY_ADAPTIVE_MODE)) {
            val defaults = runCatching {
                @Suppress("DEPRECATION")
                val info = appContext.packageManager.getPackageInfo(appContext.packageName, 0)
                initialAdaptiveSound(prefs.all.isEmpty(), info.firstInstallTime, info.lastUpdateTime)
            }.getOrDefault(AdaptiveSound())
            prefs.edit().putAdaptiveSound(readAdaptiveSound(defaults)).apply()
        }
    }

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _recentSearches = MutableStateFlow(readRecentSearches())
    val recentSearches: StateFlow<List<String>> = _recentSearches.asStateFlow()

    private fun readSettings(): AppSettings {
        // Until the user explicitly picks a theme in Settings, mirror Android's current
        // light/dark mode so the matching chip is selected instead of a generic "System".
        val stored = prefs.getString(KEY_THEME, null)
        val theme = stored?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
            ?: systemThemeMode()
        val legacyChromeDynamic = prefs.getBoolean(KEY_CHROME_DYNAMIC_ENABLED, false)
        val legacyMiniArtwork = prefs.getBoolean(KEY_MINI_ARTWORK_BG, false)
        val resolvedBarMode = prefs.getString(KEY_CHROME_BAR_TINT_MODE, null)
            ?.let { runCatching { ChromeBarTintMode.valueOf(it) }.getOrNull() }
            ?: when {
                legacyMiniArtwork -> ChromeBarTintMode.ARTWORK
                legacyChromeDynamic -> ChromeBarTintMode.THEME
                else -> ChromeBarTintMode.DEFAULT
            }
        val sharedOutlineIntensity = when {
            prefs.contains(KEY_MINI_OUTLINE_INTENSITY) -> prefs.getInt(KEY_MINI_OUTLINE_INTENSITY, 40)
            prefs.contains(KEY_BOTTOM_OUTLINE_INTENSITY) -> prefs.getInt(KEY_BOTTOM_OUTLINE_INTENSITY, 40)
            else -> 40
        }.coerceIn(0, 100)
        return AppSettings(
            themeMode = theme,
            language = readEnum(KEY_LANGUAGE, AppLanguage.SYSTEM),
            dynamicColor = prefs.getBoolean(KEY_DYNAMIC, true),
            dynamicColorStyle = readEnum(KEY_DYNAMIC_STYLE, DynamicColorStyle.EXPRESSIVE),
            expressiveSeedPalette = readEnum(KEY_EXPRESSIVE_SEED, ExpressiveSeedPalette.TAKT),
            chromeBarTintMode = resolvedBarMode,
            chromeDynamicColorEnabled = resolvedBarMode == ChromeBarTintMode.THEME,
            chromeDynamicColorPercent = prefs.getInt(KEY_CHROME_DYNAMIC_PERCENT, 50).coerceIn(0, 100),
            preferredStorefront = prefs.getString(KEY_STOREFRONT, "") ?: "",
            streamingQuality = readQuality(KEY_STREAMING_QUALITY, AudioQuality.HIGH),
            downloadQuality = readQuality(KEY_DOWNLOAD_QUALITY, AudioQuality.HIGH),
            showDownloadQualityBadge = prefs.getBoolean(KEY_SHOW_DOWNLOAD_QUALITY_BADGE, true),
            nowPlayingArtworkBackground = prefs.getBoolean(KEY_NP_ARTWORK_BG, true),
            nowPlayingAnimateBackground = prefs.getBoolean(KEY_NP_ANIMATE_BG, true),
            miniPlayerArtworkBackground = resolvedBarMode == ChromeBarTintMode.ARTWORK,
            miniPlayerArtworkIntensityPercent = prefs.getInt(KEY_MINI_ARTWORK_INTENSITY, 75).coerceIn(0, 100),
            miniPlayerAnimateBackground = prefs.getBoolean(KEY_MINI_ANIMATE_BG, true),
            bottomBarArtworkBackground = prefs.getBoolean(KEY_BOTTOM_BAR_ARTWORK_BG, false),
            chromeBarEffect = readEnum(KEY_CHROME_BAR_EFFECT, ChromeBarEffect.FLUID),
            miniPlayerOutlineEnabled = prefs.getBoolean(KEY_MINI_OUTLINE_ENABLED, false),
            miniPlayerOutlineIntensityPercent = sharedOutlineIntensity,
            bottomBarOutlineEnabled = prefs.getBoolean(KEY_BOTTOM_OUTLINE_ENABLED, false),
            showDownloadsInBottomBar = prefs.getBoolean(KEY_SHOW_DOWNLOADS_IN_BOTTOM_BAR, true),
            showHistoryInBottomBar = prefs.getBoolean(KEY_SHOW_HISTORY_IN_BOTTOM_BAR, true),
            downloadsCompactMode = prefs.getBoolean(KEY_DOWNLOADS_COMPACT_MODE, false),
            miniPlayerButtons = readMiniPlayerButtons(),
            nowPlayingProgressBarStyle = readEnum(
                KEY_NP_PROGRESS_BAR_STYLE,
                PlayerProgressBarStyle.SLIDER,
            ),
            nowPlayingProgressBarPassedEffect = readEnum(
                KEY_NP_PROGRESS_BAR_PASSED_EFFECT,
                ProgressBarPassedEffect.NONE,
            ),
            appIcon = AppIconOption.fromStoredName(prefs.getString(KEY_APP_ICON, null)),
            checkUpdatesOnStartup = prefs.getBoolean(KEY_CHECK_UPDATES_STARTUP, true),
            librarySongSort = readEnum(KEY_LIBRARY_SONG_SORT, SongSortOption.DEFAULT),
            playlistTrackSort = readEnum(KEY_PLAYLIST_TRACK_SORT, SongSortOption.DEFAULT),
            playlistStart = readEnum(KEY_PLAYLIST_START, PlaylistStart.PLAYING),
            showPlaylistNumbers = prefs.getBoolean(KEY_PLAYLIST_NUMBERS, false),
            skipTrailingSilenceAndNoise = prefs.getBoolean(KEY_SKIP_TRAILING_NOISE, false),
            crossfadeSeconds = prefs.getInt(KEY_CROSSFADE_SECONDS, 0).coerceIn(0, MAX_CROSSFADE_SECONDS),
            soundEnhancement = SoundEnhancementSettings(
                enabled = prefs.getBoolean(KEY_SOUND_ENHANCED, false),
                adaptive = readAdaptiveSound(),
                aurora = AuroraSettings.decode(prefs.getString(KEY_AURORA, null)),
                strengthPercent = prefs.getInt(KEY_STRENGTH, 100).coerceIn(0, 100),
                rumbleCut = prefs.getBoolean(KEY_RUMBLE, true),
                airLift = prefs.getBoolean(KEY_AIR, true),
                hissReduction = prefs.getBoolean(KEY_HISS, false),
                preset = readEnum(KEY_SOUND_PRESET, SoundEnhancementPreset.CLARITY),
                bassBoostPercent = prefs.getInt(KEY_SOUND_BASS, 0).coerceIn(-100, 100),
                clarityPercent = prefs.getInt(KEY_SOUND_CLARITY, 0).coerceIn(-100, 100),
            ),
            libraryPlaylistSort = readEnum(KEY_LIBRARY_PLAYLIST_SORT, PlaylistSortOption.RECENTLY_ADDED),
            libraryAlbumSort = readEnum(KEY_LIBRARY_ALBUM_SORT, AlbumSortOption.RECENTLY_ADDED),
            pinnedPlaylistIds = readPinnedPlaylistIds(),
            recentlyAddedGrid = prefs.getBoolean(KEY_RECENTLY_ADDED_GRID, false),
        )
    }

    private inline fun <reified T : Enum<T>> readEnum(key: String, fallback: T): T =
        prefs.getString(key, null)?.let { runCatching { enumValueOf<T>(it) }.getOrNull() } ?: fallback

    private fun readQuality(key: String, fallback: AudioQuality): AudioQuality =
        prefs.getString(key, null)?.let { runCatching { AudioQuality.valueOf(it) }.getOrNull() } ?: fallback

    /** Keep the unset default aligned with Android's light/dark choice on every app start. */
    fun syncAutoTheme() {
        if (prefs.contains(KEY_THEME)) return
        val mode = systemThemeMode()
        if (_settings.value.themeMode != mode) {
            _settings.value = _settings.value.copy(themeMode = mode)
        }
    }

    private fun systemThemeMode(): ThemeMode {
        val uiMode = appContext.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return if (uiMode == Configuration.UI_MODE_NIGHT_YES) ThemeMode.DARK else ThemeMode.LIGHT
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME, mode.name).apply()
        _settings.value = _settings.value.copy(themeMode = mode)
    }

    fun setLanguage(language: AppLanguage) {
        prefs.edit().putString(KEY_LANGUAGE, language.name).apply()
        _settings.value = _settings.value.copy(language = language)
    }

    fun setDynamicColor(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DYNAMIC, enabled).apply()
        _settings.value = _settings.value.copy(dynamicColor = enabled)
    }

    fun setDynamicColorStyle(style: DynamicColorStyle) {
        prefs.edit().putString(KEY_DYNAMIC_STYLE, style.name).apply()
        _settings.value = _settings.value.copy(dynamicColorStyle = style)
    }

    fun setExpressiveSeedPalette(palette: ExpressiveSeedPalette) {
        prefs.edit().putString(KEY_EXPRESSIVE_SEED, palette.name).apply()
        _settings.value = _settings.value.copy(expressiveSeedPalette = palette)
    }

    fun setChromeBarTintMode(mode: ChromeBarTintMode) {
        val isTheme = mode == ChromeBarTintMode.THEME
        val isArtwork = mode == ChromeBarTintMode.ARTWORK
        prefs.edit()
            .putString(KEY_CHROME_BAR_TINT_MODE, mode.name)
            .putBoolean(KEY_CHROME_DYNAMIC_ENABLED, isTheme)
            .putBoolean(KEY_MINI_ARTWORK_BG, isArtwork)
            .apply()
        _settings.value = _settings.value.copy(
            chromeBarTintMode = mode,
            chromeDynamicColorEnabled = isTheme,
            miniPlayerArtworkBackground = isArtwork,
        )
    }

    fun setChromeDynamicColorEnabled(enabled: Boolean) {
        setChromeBarTintMode(if (enabled) ChromeBarTintMode.THEME else ChromeBarTintMode.DEFAULT)
    }

    fun setChromeDynamicColorPercent(percent: Int) {
        val clamped = percent.coerceIn(0, 100)
        prefs.edit().putInt(KEY_CHROME_DYNAMIC_PERCENT, clamped).apply()
        _settings.value = _settings.value.copy(chromeDynamicColorPercent = clamped)
    }

    fun setPreferredStorefront(code: String) {
        val normalized = code.lowercase().takeIf { it.matches(Regex("^[a-z]{2}$")) } ?: ""
        prefs.edit().putString(KEY_STOREFRONT, normalized).apply()
        _settings.value = _settings.value.copy(preferredStorefront = normalized)
    }

    fun setStreamingQuality(quality: AudioQuality) {
        prefs.edit().putString(KEY_STREAMING_QUALITY, quality.name).apply()
        _settings.value = _settings.value.copy(streamingQuality = quality)
    }

    fun setDownloadQuality(quality: AudioQuality) {
        prefs.edit().putString(KEY_DOWNLOAD_QUALITY, quality.name).apply()
        _settings.value = _settings.value.copy(downloadQuality = quality)
    }

    fun setShowDownloadQualityBadge(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_DOWNLOAD_QUALITY_BADGE, enabled).apply()
        _settings.value = _settings.value.copy(showDownloadQualityBadge = enabled)
    }

    fun setNowPlayingArtworkBackground(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NP_ARTWORK_BG, enabled).apply()
        _settings.value = _settings.value.copy(nowPlayingArtworkBackground = enabled)
    }

    fun setNowPlayingAnimateBackground(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NP_ANIMATE_BG, enabled).apply()
        _settings.value = _settings.value.copy(nowPlayingAnimateBackground = enabled)
    }

    fun setMiniPlayerArtworkBackground(enabled: Boolean) {
        setChromeBarTintMode(if (enabled) ChromeBarTintMode.ARTWORK else ChromeBarTintMode.DEFAULT)
    }

    fun setMiniPlayerArtworkIntensityPercent(percent: Int) {
        val clamped = percent.coerceIn(0, 100)
        prefs.edit().putInt(KEY_MINI_ARTWORK_INTENSITY, clamped).apply()
        _settings.value = _settings.value.copy(miniPlayerArtworkIntensityPercent = clamped)
    }

    fun setMiniPlayerAnimateBackground(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MINI_ANIMATE_BG, enabled).apply()
        _settings.value = _settings.value.copy(miniPlayerAnimateBackground = enabled)
    }

    fun setBottomBarArtworkBackground(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BOTTOM_BAR_ARTWORK_BG, enabled).apply()
        _settings.value = _settings.value.copy(bottomBarArtworkBackground = enabled)
    }

    fun setChromeBarEffect(effect: ChromeBarEffect) {
        prefs.edit().putString(KEY_CHROME_BAR_EFFECT, effect.name).apply()
        _settings.value = _settings.value.copy(chromeBarEffect = effect)
    }

    fun setMiniPlayerOutlineEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MINI_OUTLINE_ENABLED, enabled).apply()
        _settings.value = _settings.value.copy(miniPlayerOutlineEnabled = enabled)
    }

    fun setMiniPlayerOutlineIntensityPercent(percent: Int) {
        val clamped = percent.coerceIn(0, 100)
        prefs.edit()
            .putInt(KEY_MINI_OUTLINE_INTENSITY, clamped)
            .remove(KEY_BOTTOM_OUTLINE_INTENSITY)
            .apply()
        _settings.value = _settings.value.copy(miniPlayerOutlineIntensityPercent = clamped)
    }

    fun setBottomBarOutlineEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BOTTOM_OUTLINE_ENABLED, enabled).apply()
        _settings.value = _settings.value.copy(bottomBarOutlineEnabled = enabled)
    }

    fun setShowDownloadsInBottomBar(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_DOWNLOADS_IN_BOTTOM_BAR, enabled).apply()
        _settings.value = _settings.value.copy(showDownloadsInBottomBar = enabled)
    }

    fun setShowHistoryInBottomBar(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_HISTORY_IN_BOTTOM_BAR, enabled).apply()
        _settings.value = _settings.value.copy(showHistoryInBottomBar = enabled)
    }

    fun setDownloadsCompactMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DOWNLOADS_COMPACT_MODE, enabled).apply()
        _settings.value = _settings.value.copy(downloadsCompactMode = enabled)
    }

    fun setMiniPlayerButtons(buttons: List<MiniPlayerButton>) {
        val normalized = normalizeMiniPlayerButtons(buttons)
        prefs.edit().putString(KEY_MINI_PLAYER_BUTTONS, normalized.joinToString(",") { it.name }).apply()
        _settings.value = _settings.value.copy(miniPlayerButtons = normalized)
    }

    fun setNowPlayingProgressBarStyle(style: PlayerProgressBarStyle) {
        prefs.edit().putString(KEY_NP_PROGRESS_BAR_STYLE, style.name).apply()
        _settings.value = _settings.value.copy(nowPlayingProgressBarStyle = style)
    }

    fun setNowPlayingProgressBarPassedEffect(effect: ProgressBarPassedEffect) {
        prefs.edit().putString(KEY_NP_PROGRESS_BAR_PASSED_EFFECT, effect.name).apply()
        _settings.value = _settings.value.copy(nowPlayingProgressBarPassedEffect = effect)
    }

    fun setAppIcon(option: AppIconOption) {
        prefs.edit().putString(KEY_APP_ICON, option.name).apply()
        _settings.value = _settings.value.copy(appIcon = option)
        try {
            AppIconManager.apply(appContext, option)
        } catch (_: Exception) {
        }
    }

    fun setCheckUpdatesOnStartup(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CHECK_UPDATES_STARTUP, enabled).apply()
        _settings.value = _settings.value.copy(checkUpdatesOnStartup = enabled)
    }

    fun setLibrarySongSort(option: SongSortOption) {
        prefs.edit().putString(KEY_LIBRARY_SONG_SORT, option.name).apply()
        _settings.value = _settings.value.copy(librarySongSort = option)
    }

    fun setShowPlaylistNumbers(show: Boolean) {
        prefs.edit().putBoolean(KEY_PLAYLIST_NUMBERS, show).apply()
        _settings.value = _settings.value.copy(showPlaylistNumbers = show)
    }

    fun setSkipTrailingSilenceAndNoise(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SKIP_TRAILING_NOISE, enabled).apply()
        _settings.value = _settings.value.copy(skipTrailingSilenceAndNoise = enabled)
    }

    fun setCrossfadeSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(0, MAX_CROSSFADE_SECONDS)
        prefs.edit().putInt(KEY_CROSSFADE_SECONDS, clamped).apply()
        _settings.value = _settings.value.copy(crossfadeSeconds = clamped)
    }

    private fun readAdaptiveSound(defaults: AdaptiveSound = AdaptiveSound()): AdaptiveSound {
        val legacyFallback = if (prefs.contains(KEY_SOUND_DETAIL_RESTORATION)) {
            EnhancementMode.fromLegacy(prefs.getBoolean(KEY_SOUND_DETAIL_RESTORATION, false))
        } else {
            defaults.mode
        }
        return AdaptiveSound(
            mode = readEnum(KEY_ADAPTIVE_MODE, legacyFallback),
            intensity = prefs.getInt(KEY_INTENSITY, defaults.intensity),
            preserveVolume = prefs.getBoolean(KEY_PRESERVE_VOLUME, defaults.preserveVolume),
            reduceNoise = prefs.getBoolean(KEY_REDUCE_NOISE, defaults.reduceNoise),
            fullness = prefs.getInt(KEY_FULLNESS, defaults.fullness),
            width = prefs.getInt(KEY_WIDTH, defaults.width),
            detail = prefs.getInt(KEY_DETAIL, defaults.detail),
            presence = prefs.getInt(KEY_PRESENCE, defaults.presence),
            noiseReduction = prefs.getInt(KEY_NOISE_REDUCTION, defaults.noiseReduction),
        ).normalized()
    }

    private fun SharedPreferences.Editor.putAdaptiveSound(sound: AdaptiveSound) = apply {
        putBoolean(KEY_SOUND_DETAIL_RESTORATION, sound.active)
        putString(KEY_ADAPTIVE_MODE, sound.mode.name)
        putInt(KEY_INTENSITY, sound.intensity)
        putBoolean(KEY_PRESERVE_VOLUME, sound.preserveVolume)
        putBoolean(KEY_REDUCE_NOISE, sound.reduceNoise)
        putInt(KEY_FULLNESS, sound.fullness)
        putInt(KEY_WIDTH, sound.width)
        putInt(KEY_DETAIL, sound.detail)
        putInt(KEY_PRESENCE, sound.presence)
        putInt(KEY_NOISE_REDUCTION, sound.noiseReduction)
    }

    fun setSound(settings: SoundEnhancementSettings) {
        prefs.edit()
            .putBoolean(KEY_SOUND_ENHANCED, settings.enabled)
            .putAdaptiveSound(settings.adaptive)
            .putString(KEY_AURORA, settings.aurora.encode())
            .putString(KEY_SOUND_PRESET, settings.preset.name)
            .putInt(KEY_SOUND_BASS, settings.bassBoostPercent)
            .putInt(KEY_SOUND_CLARITY, settings.clarityPercent)
            .putInt(KEY_STRENGTH, settings.strengthPercent)
            .putBoolean(KEY_RUMBLE, settings.rumbleCut)
            .putBoolean(KEY_AIR, settings.airLift)
            .putBoolean(KEY_HISS, settings.hissReduction)
            .apply()
        _settings.value = _settings.value.copy(soundEnhancement = settings)
    }

    fun setPlaylistStart(mode: PlaylistStart) {
        prefs.edit().putString(KEY_PLAYLIST_START, mode.name).apply()
        _settings.value = _settings.value.copy(playlistStart = mode)
    }

    internal fun playlistPosition(key: String): PlaylistPosition? {
        val fields = prefs.getString("position_$key", null)?.split(':', limit = 3) ?: return null
        val row = fields.firstOrNull()?.toIntOrNull() ?: return null
        val offset = fields.getOrNull(1)?.toIntOrNull()?.coerceAtLeast(0) ?: return null
        return PlaylistPosition(row, offset, fields.getOrNull(2)?.takeIf { it.isNotEmpty() })
    }

    internal fun savePlaylistPosition(key: String, position: PlaylistPosition) {
        val value = "${position.row}:${position.offset}:${position.trackKey.orEmpty()}"
        val tracked = prefs.getString(KEY_POSITION_KEYS, "")
            .orEmpty()
            .split('\u001f')
            .filter { it.isNotBlank() && it != key }
        val updated = listOf(key) + tracked
        val kept = updated.take(MAX_SAVED_PLAYLIST_POSITIONS)
        val evicted = updated.drop(MAX_SAVED_PLAYLIST_POSITIONS)
        prefs.edit().apply {
            putString("position_$key", value)
            putString(KEY_POSITION_KEYS, kept.joinToString("\u001f"))
            for (oldKey in evicted) remove("position_$oldKey")
        }.apply()
    }

    internal fun removePlaylistPositions(playlistId: String) {
        if (playlistId.isBlank()) return
        val needle = ":$playlistId:"
        val allMatching = prefs.all.keys.filter { it.startsWith("position_") && needle in it }
        val tracked = prefs.getString(KEY_POSITION_KEYS, "")
            .orEmpty()
            .split('\u001f')
            .filter { it.isNotBlank() && needle !in it }
        prefs.edit().apply {
            for (prefKey in allMatching) remove(prefKey)
            if (tracked.isEmpty()) remove(KEY_POSITION_KEYS)
            else putString(KEY_POSITION_KEYS, tracked.joinToString("\u001f"))
        }.apply()
    }

    fun setPlaylistTrackSort(option: SongSortOption) {
        prefs.edit().putString(KEY_PLAYLIST_TRACK_SORT, option.name).apply()
        _settings.value = _settings.value.copy(playlistTrackSort = option)
    }

    fun setLibraryPlaylistSort(option: PlaylistSortOption) {
        prefs.edit().putString(KEY_LIBRARY_PLAYLIST_SORT, option.name).apply()
        _settings.value = _settings.value.copy(libraryPlaylistSort = option)
    }

    fun setLibraryAlbumSort(option: AlbumSortOption) {
        prefs.edit().putString(KEY_LIBRARY_ALBUM_SORT, option.name).apply()
        _settings.value = _settings.value.copy(libraryAlbumSort = option)
    }

    fun pinPlaylist(id: String) {
        val clean = id.trim()
        if (clean.isBlank()) return
        val current = _settings.value.pinnedPlaylistIds
        if (clean in current) return
        val next = current + clean
        prefs.edit().putString(KEY_PINNED_PLAYLISTS, next.joinToString("\u001f")).apply()
        _settings.value = _settings.value.copy(pinnedPlaylistIds = next)
    }

    fun unpinPlaylist(id: String) {
        val current = _settings.value.pinnedPlaylistIds
        val next = current.filterNot { it == id }
        if (next.size == current.size) return
        if (next.isEmpty()) {
            prefs.edit().remove(KEY_PINNED_PLAYLISTS).apply()
        } else {
            prefs.edit().putString(KEY_PINNED_PLAYLISTS, next.joinToString("\u001f")).apply()
        }
        _settings.value = _settings.value.copy(pinnedPlaylistIds = next)
    }

    fun setRecentlyAddedGrid(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_RECENTLY_ADDED_GRID, enabled).apply()
        _settings.value = _settings.value.copy(recentlyAddedGrid = enabled)
    }

    fun addRecentSearch(query: String) {
        val clean = query.trim()
        if (clean.length < 2) return
        val next = (listOf(clean) + _recentSearches.value.filterNot { it.equals(clean, ignoreCase = true) }).take(8)
        _recentSearches.value = next
        prefs.edit().putString(KEY_RECENT_SEARCHES, next.joinToString("\u001f")).apply()
    }

    fun clearRecentSearches() {
        _recentSearches.value = emptyList()
        prefs.edit().remove(KEY_RECENT_SEARCHES).apply()
    }

    fun exportBackup(): AppPrefsBackup {
        val current = _settings.value
        val sound = current.soundEnhancement
        val positions = buildMap {
            for ((k, v) in prefs.all) {
                if (k.startsWith("position_") && v is String && v.isNotBlank()) {
                    put(k.removePrefix("position_"), v)
                }
            }
        }
        return AppPrefsBackup(
            themeMode = current.themeMode.name,
            language = current.language.name,
            dynamicColor = current.dynamicColor,
            dynamicColorStyle = current.dynamicColorStyle.name,
            expressiveSeedPalette = current.expressiveSeedPalette.name,
            chromeBarTintMode = current.chromeBarTintMode.name,
            chromeDynamicColorEnabled = current.chromeDynamicColorEnabled,
            chromeDynamicColorPercent = current.chromeDynamicColorPercent,
            preferredStorefront = current.preferredStorefront,
            streamingQuality = current.streamingQuality.name,
            downloadQuality = current.downloadQuality.name,
            showDownloadQualityBadge = current.showDownloadQualityBadge,
            nowPlayingArtworkBackground = current.nowPlayingArtworkBackground,
            nowPlayingAnimateBackground = current.nowPlayingAnimateBackground,
            miniPlayerArtworkBackground = current.miniPlayerArtworkBackground,
            miniPlayerArtworkIntensityPercent = current.miniPlayerArtworkIntensityPercent,
            miniPlayerAnimateBackground = current.miniPlayerAnimateBackground,
            bottomBarArtworkBackground = current.bottomBarArtworkBackground,
            chromeBarEffect = current.chromeBarEffect.name,
            miniPlayerOutlineEnabled = current.miniPlayerOutlineEnabled,
            miniPlayerOutlineIntensityPercent = current.miniPlayerOutlineIntensityPercent,
            bottomBarOutlineEnabled = current.bottomBarOutlineEnabled,
            showDownloadsInBottomBar = current.showDownloadsInBottomBar,
            showHistoryInBottomBar = current.showHistoryInBottomBar,
            downloadsCompactMode = current.downloadsCompactMode,
            miniPlayerButtons = current.miniPlayerButtons.map { it.name },
            nowPlayingProgressBarStyle = current.nowPlayingProgressBarStyle.name,
            nowPlayingProgressBarPassedEffect = current.nowPlayingProgressBarPassedEffect.name,
            appIcon = current.appIcon.name,
            checkUpdatesOnStartup = current.checkUpdatesOnStartup,
            librarySongSort = current.librarySongSort.name,
            playlistTrackSort = current.playlistTrackSort.name,
            playlistStart = current.playlistStart.name,
            showPlaylistNumbers = current.showPlaylistNumbers,
            skipTrailingSilenceAndNoise = current.skipTrailingSilenceAndNoise,
            crossfadeSeconds = current.crossfadeSeconds,
            soundEnabled = sound.enabled,
            soundDetailRestoration = sound.adaptive.active,
            soundAdaptive = sound.adaptive,
            aurora = sound.aurora,
            soundPreset = sound.preset.name,
            soundBassBoostPercent = sound.bassBoostPercent,
            soundClarityPercent = sound.clarityPercent,
            soundStrengthPercent = sound.strengthPercent,
            soundRumbleCut = sound.rumbleCut,
            soundAirLift = sound.airLift,
            soundHissReduction = sound.hissReduction,
            libraryPlaylistSort = current.libraryPlaylistSort.name,
            libraryAlbumSort = current.libraryAlbumSort.name,
            pinnedPlaylistIds = current.pinnedPlaylistIds,
            recentlyAddedGrid = current.recentlyAddedGrid,
            recentSearches = _recentSearches.value,
            playlistPositions = positions,
        )
    }

    fun importBackup(backup: AppPrefsBackup) {
        val previousIcon = _settings.value.appIcon
        val keptPositions = backup.playlistPositions.entries.take(MAX_SAVED_PLAYLIST_POSITIONS)
        val editor = prefs.edit()
        for (key in prefs.all.keys) {
            if (key.startsWith("position_")) editor.remove(key)
        }
        val importedBarMode = backup.chromeBarTintMode
            .takeIf { it.isNotBlank() }
            ?.let { runCatching { ChromeBarTintMode.valueOf(it) }.getOrNull() }
            ?: when {
                backup.miniPlayerArtworkBackground -> ChromeBarTintMode.ARTWORK
                backup.chromeDynamicColorEnabled -> ChromeBarTintMode.THEME
                else -> ChromeBarTintMode.DEFAULT
            }
        val importedOutlineIntensity = (
            if (!backup.miniPlayerOutlineEnabled && backup.bottomBarOutlineEnabled && backup.bottomBarOutlineIntensityPercent != null) {
                backup.bottomBarOutlineIntensityPercent
            } else {
                backup.miniPlayerOutlineIntensityPercent
            }
        ).coerceIn(0, 100)
        editor
            .putString(KEY_THEME, backup.themeMode)
            .putString(KEY_LANGUAGE, backup.language)
            .putBoolean(KEY_DYNAMIC, backup.dynamicColor)
            .putString(KEY_DYNAMIC_STYLE, backup.dynamicColorStyle)
            .putString(
                KEY_EXPRESSIVE_SEED,
                if (backup.expressiveSeedPalette.equals("SONORA", ignoreCase = true)) {
                    ExpressiveSeedPalette.TAKT.name
                } else {
                    backup.expressiveSeedPalette
                },
            )
            .putString(KEY_CHROME_BAR_TINT_MODE, importedBarMode.name)
            .putBoolean(KEY_CHROME_DYNAMIC_ENABLED, importedBarMode == ChromeBarTintMode.THEME)
            .putInt(KEY_CHROME_DYNAMIC_PERCENT, backup.chromeDynamicColorPercent.coerceIn(0, 100))
            .putString(KEY_STOREFRONT, backup.preferredStorefront.lowercase().takeIf { it.matches(Regex("^[a-z]{2}$")) } ?: "")
            .putString(KEY_STREAMING_QUALITY, backup.streamingQuality)
            .putString(KEY_DOWNLOAD_QUALITY, backup.downloadQuality)
            .putBoolean(KEY_SHOW_DOWNLOAD_QUALITY_BADGE, backup.showDownloadQualityBadge)
            .putBoolean(KEY_NP_ARTWORK_BG, backup.nowPlayingArtworkBackground)
            .putBoolean(KEY_NP_ANIMATE_BG, backup.nowPlayingAnimateBackground)
            .putBoolean(KEY_MINI_ARTWORK_BG, importedBarMode == ChromeBarTintMode.ARTWORK)
            .putInt(KEY_MINI_ARTWORK_INTENSITY, backup.miniPlayerArtworkIntensityPercent.coerceIn(0, 100))
            .putBoolean(KEY_MINI_ANIMATE_BG, backup.miniPlayerAnimateBackground)
            .putBoolean(KEY_BOTTOM_BAR_ARTWORK_BG, backup.bottomBarArtworkBackground)
            .putString(KEY_CHROME_BAR_EFFECT, backup.chromeBarEffect)
            .putBoolean(KEY_MINI_OUTLINE_ENABLED, backup.miniPlayerOutlineEnabled)
            .putInt(KEY_MINI_OUTLINE_INTENSITY, importedOutlineIntensity)
            .putBoolean(KEY_BOTTOM_OUTLINE_ENABLED, backup.bottomBarOutlineEnabled)
            .remove(KEY_BOTTOM_OUTLINE_INTENSITY)
            .putBoolean(KEY_SHOW_DOWNLOADS_IN_BOTTOM_BAR, backup.showDownloadsInBottomBar)
            .putBoolean(KEY_SHOW_HISTORY_IN_BOTTOM_BAR, backup.showHistoryInBottomBar)
            .putBoolean(KEY_DOWNLOADS_COMPACT_MODE, backup.downloadsCompactMode)
            .putString(
                KEY_MINI_PLAYER_BUTTONS,
                normalizeMiniPlayerButtons(
                    backup.miniPlayerButtons.mapNotNull { runCatching { MiniPlayerButton.valueOf(it) }.getOrNull() },
                ).joinToString(",") { it.name },
            )
            .putString(KEY_NP_PROGRESS_BAR_STYLE, backup.nowPlayingProgressBarStyle)
            .putString(KEY_NP_PROGRESS_BAR_PASSED_EFFECT, backup.nowPlayingProgressBarPassedEffect)
            .putString(KEY_APP_ICON, AppIconOption.fromStoredName(backup.appIcon).name)
            .putBoolean(KEY_CHECK_UPDATES_STARTUP, backup.checkUpdatesOnStartup)
            .putString(KEY_LIBRARY_SONG_SORT, backup.librarySongSort)
            .putString(KEY_PLAYLIST_TRACK_SORT, backup.playlistTrackSort)
            .putString(KEY_PLAYLIST_START, backup.playlistStart)
            .putBoolean(KEY_PLAYLIST_NUMBERS, backup.showPlaylistNumbers)
            .putBoolean(KEY_SKIP_TRAILING_NOISE, backup.skipTrailingSilenceAndNoise)
            .putInt(KEY_CROSSFADE_SECONDS, backup.crossfadeSeconds.coerceIn(0, MAX_CROSSFADE_SECONDS))
            .putBoolean(KEY_SOUND_ENHANCED, backup.soundEnabled)
            .putAdaptiveSound(backup.restoredAdaptiveSound())
            .putString(KEY_AURORA, backup.aurora.normalized().encode())
            .putString(KEY_SOUND_PRESET, backup.soundPreset)
            .putInt(KEY_SOUND_BASS, backup.soundBassBoostPercent.coerceIn(-100, 100))
            .putInt(KEY_SOUND_CLARITY, backup.soundClarityPercent.coerceIn(-100, 100))
            .putInt(KEY_STRENGTH, backup.soundStrengthPercent.coerceIn(0, 100))
            .putBoolean(KEY_RUMBLE, backup.soundRumbleCut)
            .putBoolean(KEY_AIR, backup.soundAirLift)
            .putBoolean(KEY_HISS, backup.soundHissReduction)
            .putString(KEY_LIBRARY_PLAYLIST_SORT, backup.libraryPlaylistSort)
            .putString(KEY_LIBRARY_ALBUM_SORT, backup.libraryAlbumSort)
            .putBoolean(KEY_RECENTLY_ADDED_GRID, backup.recentlyAddedGrid)
        val pinned = backup.pinnedPlaylistIds.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (pinned.isEmpty()) editor.remove(KEY_PINNED_PLAYLISTS) else editor.putString(KEY_PINNED_PLAYLISTS, pinned.joinToString("\u001f"))
        val searches = backup.recentSearches.map { it.trim() }.filter { it.length >= 2 }.distinct().take(8)
        if (searches.isEmpty()) editor.remove(KEY_RECENT_SEARCHES) else editor.putString(KEY_RECENT_SEARCHES, searches.joinToString("\u001f"))
        if (keptPositions.isEmpty()) {
            editor.remove(KEY_POSITION_KEYS)
        } else {
            editor.putString(KEY_POSITION_KEYS, keptPositions.joinToString("\u001f") { it.key })
            for ((posKey, posValue) in keptPositions) {
                editor.putString("position_$posKey", posValue)
            }
        }
        editor.apply()
        val updated = readSettings()
        _settings.value = updated
        _recentSearches.value = readRecentSearches()
        if (updated.appIcon != previousIcon) {
            try {
                AppIconManager.apply(appContext, updated.appIcon)
            } catch (_: Exception) {
            }
        }
    }

    private fun readRecentSearches(): List<String> =
        prefs.getString(KEY_RECENT_SEARCHES, "")
            .orEmpty()
            .split('\u001f')
            .map { it.trim() }
            .filter { it.isNotBlank() }

    private fun readMiniPlayerButtons(): List<MiniPlayerButton> {
        val raw = prefs.getString(KEY_MINI_PLAYER_BUTTONS, null) ?: return DEFAULT_MINI_PLAYER_BUTTONS
        val parsed = raw.split(',')
            .mapNotNull { token -> token.trim().takeIf { it.isNotEmpty() }?.let { runCatching { MiniPlayerButton.valueOf(it) }.getOrNull() } }
        return normalizeMiniPlayerButtons(parsed)
    }

    private fun readPinnedPlaylistIds(): List<String> =
        prefs.getString(KEY_PINNED_PLAYLISTS, "")
            .orEmpty()
            .split('\u001f')
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()

    private companion object {
        const val KEY_THEME = "theme_mode"
        const val KEY_LANGUAGE = "app_language"
        const val KEY_DYNAMIC = "dynamic_color"
        const val KEY_DYNAMIC_STYLE = "dynamic_color_style"
        const val KEY_EXPRESSIVE_SEED = "expressive_seed_palette"
        const val KEY_CHROME_BAR_TINT_MODE = "chrome_bar_tint_mode"
        const val KEY_CHROME_DYNAMIC_ENABLED = "chrome_dynamic_color_enabled"
        const val KEY_CHROME_DYNAMIC_PERCENT = "chrome_dynamic_color_percent"
        const val KEY_STOREFRONT = "storefront"
        const val KEY_STREAMING_QUALITY = "streaming_quality"
        const val KEY_DOWNLOAD_QUALITY = "download_quality"
        const val KEY_SHOW_DOWNLOAD_QUALITY_BADGE = "show_download_quality_badge"
        const val KEY_NP_ARTWORK_BG = "np_artwork_bg"
        const val KEY_NP_ANIMATE_BG = "np_animate_bg"
        const val KEY_MINI_ARTWORK_BG = "mini_artwork_bg"
        const val KEY_MINI_ARTWORK_INTENSITY = "mini_artwork_intensity"
        const val KEY_MINI_ANIMATE_BG = "mini_animate_bg"
        const val KEY_BOTTOM_BAR_ARTWORK_BG = "bottom_bar_artwork_bg"
        const val KEY_CHROME_BAR_EFFECT = "chrome_bar_effect"
        const val KEY_MINI_OUTLINE_ENABLED = "mini_outline_enabled"
        const val KEY_MINI_OUTLINE_INTENSITY = "mini_outline_intensity"
        const val KEY_BOTTOM_OUTLINE_ENABLED = "bottom_outline_enabled"
        const val KEY_BOTTOM_OUTLINE_INTENSITY = "bottom_outline_intensity"
        const val KEY_SHOW_DOWNLOADS_IN_BOTTOM_BAR = "show_downloads_in_bottom_bar"
        const val KEY_SHOW_HISTORY_IN_BOTTOM_BAR = "show_history_in_bottom_bar"
        const val KEY_DOWNLOADS_COMPACT_MODE = "downloads_compact_mode"
        const val KEY_MINI_PLAYER_BUTTONS = "mini_player_buttons"
        const val KEY_NP_PROGRESS_BAR_STYLE = "np_progress_bar_style"
        const val KEY_NP_PROGRESS_BAR_PASSED_EFFECT = "np_progress_bar_passed_effect"
        const val KEY_APP_ICON = "app_icon"
        const val KEY_CHECK_UPDATES_STARTUP = "check_updates_on_startup"
        const val KEY_LIBRARY_SONG_SORT = "library_song_sort"
        const val KEY_PLAYLIST_TRACK_SORT = "playlist_track_sort"
        const val KEY_PLAYLIST_START = "playlist_start"
        const val KEY_PLAYLIST_NUMBERS = "show_playlist_numbers"
        const val KEY_SKIP_TRAILING_NOISE = "skip_trailing_silence_and_noise"
        const val KEY_CROSSFADE_SECONDS = "crossfade_seconds"
        const val KEY_STRENGTH = "sound_strength"
        const val KEY_RUMBLE = "sound_rumble_cut"
        const val KEY_AIR = "sound_air_lift"
        const val KEY_HISS = "sound_hiss_reduction"
        const val KEY_SOUND_ENHANCED = "sound_enhanced"
        const val KEY_SOUND_DETAIL_RESTORATION = "sound_detail_restoration"
        const val KEY_AURORA = "aurora_v1"
        const val KEY_ADAPTIVE_MODE = "adaptive_mode"
        const val KEY_INTENSITY = "adaptive_intensity"
        const val KEY_PRESERVE_VOLUME = "adaptive_preserve_volume"
        const val KEY_REDUCE_NOISE = "adaptive_reduce_noise"
        const val KEY_FULLNESS = "adaptive_fullness"
        const val KEY_WIDTH = "adaptive_width"
        const val KEY_DETAIL = "adaptive_detail"
        const val KEY_PRESENCE = "adaptive_presence"
        const val KEY_NOISE_REDUCTION = "adaptive_noise_reduction"
        const val KEY_SOUND_PRESET = "sound_preset"
        const val KEY_SOUND_BASS = "sound_bass_boost"
        const val KEY_SOUND_CLARITY = "sound_clarity_boost"
        const val KEY_LIBRARY_PLAYLIST_SORT = "library_playlist_sort"
        const val KEY_LIBRARY_ALBUM_SORT = "library_album_sort"
        const val KEY_PINNED_PLAYLISTS = "pinned_playlists"
        const val KEY_RECENTLY_ADDED_GRID = "recently_added_grid"
        const val KEY_RECENT_SEARCHES = "recent_searches"
        const val KEY_POSITION_KEYS = "playlist_position_keys"
        const val MAX_SAVED_PLAYLIST_POSITIONS = 80
    }
}
