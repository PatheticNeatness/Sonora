package com.sonora.music.ui

import com.sonora.music.core.PlaylistStart
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import com.sonora.music.core.AlbumSortOption
import com.sonora.music.core.AppLanguage
import com.sonora.music.core.AudioQuality
import com.sonora.music.core.DynamicColorStyle
import com.sonora.music.core.ExpressiveSeedPalette
import com.sonora.music.core.PlayerProgressBarStyle
import com.sonora.music.core.ProgressBarPassedEffect
import com.sonora.music.core.PlaylistSortOption
import com.sonora.music.core.SongDownloadFilter
import com.sonora.music.core.SongSortOption
import com.sonora.music.core.EnhancementMode
import com.sonora.music.core.SoundEnhancementPreset
import com.sonora.music.core.ThemeMode
import java.util.Locale

@Immutable
class SonoraStrings(
    val languageCode: String,
    // Navigation & common actions
    val tabHome: String,
    val tabSearch: String,
    val tabLibrary: String,
    val tabDownloads: String,
    val settings: String,
    val back: String,
    val close: String,
    val cancel: String,
    val save: String,
    val create: String,
    val delete: String,
    val retry: String,
    val dismiss: String,
    val hide: String,
    val later: String,
    val clear: String,
    val seeAll: String,
    val moreOptions: String,
    val selected: String,
    val play: String,
    val pause: String,
    val shuffle: String,
    val previous: String,
    val next: String,
    val signIn: String,
    val signOut: String,
    val download: String,
    val removeAll: String,
    val removeDownload: String,
    val removeAllDownloads: String,
    val aboutSong: String,
    val addToLibrary: String,
    val addToPlaylist: String,
    val newPlaylist: String,
    val editPlaylist: String,
    val deletePlaylist: String,
    val changeCover: String,
    val copyPath: String,
    val copied: String,
    val openGitHub: String,
    val viewOnGitHub: String,
    val installUpdate: String,
    val checkForUpdates: String,
    val checkAgain: String,

    // Home
    val listenNow: String,
    val appleMusicCharts: String,
    val settingsSubtitle: String,
    val signInSubtitle: String,
    val loadingHome: String,
    val topSongs: String,
    val topAlbums: String,
    val topPlaylists: String,
    val recentlyPlayed: String,
    val recentlyAdded: String,
    val nothingRecentlyAddedMessage: String,
    val yourLibrary: String,
    val chartRankOne: String,
    val playFullChart: String,
    val noChartsYet: String,
    val noChartsMessage: String,
    val syncHome: String,
    val syncCharts: String,

    // Search
    val searchPlaceholder: String,
    val clearSearch: String,
    val searchingAppleMusic: String,
    val recentSearches: String,
    val searchAppleMusicTitle: String,
    val searchAppleMusicMessage: String,
    val songs: String,
    val albums: String,
    val playlists: String,
    val artists: String,
    val artist: String,
    val noResultsHint: String,

    // Library
    val signInForLibraryTitle: String,
    val signInForLibraryMessage: String,
    val loadingLibrary: String,
    val noPlaylistsYet: String,
    val noPlaylistsMessage: String,
    val noLibrarySongsYet: String,
    val noLibrarySongsMessage: String,
    val noLibraryAlbumsYet: String,
    val noLibraryAlbumsMessage: String,
    val downloadAllSongs: String,
    val sortBy: String,
    val restoreHiddenPlaylists: String,
    val createPlaylistCta: String,

    // Downloads
    val downloadsSubtitleSaved: String,
    val removeAllDownloadsTitle: String,
    val signInForOfflineTitle: String,
    val signInForOfflineMessage: String,
    val inProgress: String,
    val noDownloadsYet: String,
    val noDownloadsMessage: String,
    val savedOnDevice: String,
    val offlineAudio: String,
    val downloadedAudio: String,
    val needsOnlineLicense: String,
    val licenseConnectionError: String,
    val previewClip: String,
    val lyricsLabel: String,
    val queued: String,
    val downloading: String,
    val downloadFailed: String,

    // Detail screens
    val downloadPlaylist: String,
    val downloadAlbum: String,
    val removeFromPlaylist: String,
    val endOfQueue: String,
    val upNext: String,
    val tracksWord: String,

    // Now Playing & Lyrics
    val nowPlaying: String,
    val nothingPlaying: String,
    val nothingPlayingMessage: String,
    val audioQualityTitle: String,
    val audioQualityInfo: String,
    val audioQualityPending: String,
    val qualitySource: String,
    val qualityProcessing: String,
    val qualityTranscodedOnDevice: String,
    val qualityOriginalStream: String,
    val qualityCodec: String,
    val qualityBitrate: String,
    val qualitySampleRate: String,
    val qualityBitDepth: String,
    val qualityChannels: String,
    val channelMono: String,
    val channelStereo: String,
    val findInPlaylist: String,
    val findInAlbum: String,
    val findInLibrarySongs: String,
    val findInChart: String,
    val findInDownloads: String,
    val searchingPlaylists: String,
    val downloadSongAndLyrics: String,
    val retryDownload: String,
    val loadingLyrics: String,
    val noLyricsAvailable: String,
    val noLyricsMessage: String,
    val lyricsSavedOffline: String,
    val lyricsTapToSeek: String,

    // Settings
    val sectionAccount: String,
    val sectionAudioPlayback: String,
    val sectionAppearancePlayer: String,
    val sectionCatalog: String,
    val sectionUpdatesAbout: String,
    val signedIn: String,
    val signInAccountPrompt: String,
    val signOutConfirmTitle: String,
    val signOutConfirmMessage: String,
    val subscription: String,
    val subActive: String,
    val subInactive: String,
    val subChecking: String,
    val subUnavailable: String,
    val subNotReported: String,
    val subIndividual: String,
    val subFamily: String,
    val subStudent: String,
    val catalogPlayback: String,
    val fullTracks: String,
    val previewClipsOnly: String,
    val sessionSaved: String,
    val streamingQuality: String,
    val downloadQuality: String,
    val showDownloadQualityBadgeTitle: String,
    val showDownloadQualityBadgeSubtitle: String,
    val bestTag: String,
    val theme: String,
    val themeSystem: String,
    val themeLight: String,
    val themeDark: String,
    val language: String,
    val languageSystemDefault: String,
    val chooseLanguage: String,
    val dynamicColor: String,
    val dynamicColorSubtitle: String,
    val dynamicColorUnsupported: String,
    val artworkBgTitle: String,
    val artworkBgSubtitle: String,
    val animateBgTitle: String,
    val animateBgSubtitle: String,
    val progressBarTitle: String,
    val progressBarSubtitle: String,
    val progressStyleSlider: String,
    val progressStyleLinear: String,
    val progressStyleWavy: String,
    val progressStyleBold: String,
    val progressStyleSegmented: String,
    val progressStyleDotted: String,
    val appIcon: String,
    val storefront: String,
    val storefrontRegionHint: String,
    val chooseStorefront: String,
    val checkUpdatesStartupTitle: String,
    val checkUpdatesStartupSubtitle: String,
    val checkingReleases: String,
    val upToDate: String,
    val updateAvailableGeneric: String,
    val readyToInstallTitle: String,
    val readyToInstallMessage: String,
    val aboutFooter: String,

    // Components / Sign-in / Dialogs / Song Info
    val signInCardTitle: String,
    val signInCardMessage: String,
    val somethingWentWrong: String,
    val noInternet: String,
    val lookForArtwork: String,
    val searchingArtwork: String,
    val noArtworkFound: String,
    val artworkSearchFailed: String,
    val artworkApplyFailed: String,
    val artworkUpdated: String,
    val syncFailedPrefix: String,
    val createNewPlaylist: String,
    val createAndAdd: String,
    val noLibraryPlaylistsHint: String,
    val playlistNameLabel: String,
    val playlistDescriptionLabel: String,
    val pickCover: String,
    val resetCover: String,
    val fileAndStorage: String,
    val trackCredits: String,
    val trackDetails: String,
    val statusLabel: String,
    val sizeLabel: String,
    val downloadedLabel: String,
    val protectionLabel: String,
    val savedOfflineLabel: String,
    val noteLabel: String,
    val locationOnDevice: String,
    val mainFileLabel: String,
    val notDownloadedStreamingOnly: String,
    val loadingCredits: String,
    val creditsOfflineUnavailable: String,
    val signInWithApple: String,
    val secureWebSignIn: String,
    val loadingAppleSignIn: String,
    val verifyingWithApple: String,
    val reloadPage: String,

    // Sort labels
    val sortDefault: String,
    val sortRecentlyAdded: String,
    val sortLastModified: String,
    val sortTitle: String,
    val sortArtist: String,
    val sortAlbum: String,

    // Audio quality labels
    val qualityStandardLabel: String,
    val qualityStandardDetail: String,
    val qualityHighLabel: String,
    val qualityHighDetail: String,
    val qualityLosslessLabel: String,
    val qualityLosslessDetail: String,
    val qualityHiResLabel: String,
    val qualityHiResDetail: String,
) {
    val installingUpdate: String
        get() = when (languageCode) {
            "ru" -> "Устанавливаем обновление…"
            "fr" -> "Installation de la mise à jour…"
            "ko" -> "업데이트 설치 중…"
            else -> "Installing update…"
        }

    val waitingForInternet: String
        get() = when (languageCode) {
            "ru" -> "Ожидаем подключения к интернету"
            "fr" -> "En attente de connexion Internet"
            "ko" -> "인터넷 연결 대기 중"
            else -> "Waiting for internet"
        }

    val playlistNumbersTitle: String
        get() = when (languageCode) {
            "ru" -> "Номера треков в плейлистах и альбомах"
            "fr" -> "Numéros des titres (playlists et albums)"
            "ko" -> "플레이리스트 및 앨범 곡 번호"
            else -> "Track numbers in playlists & albums"
        }

    val playlistNumbersDescription: String
        get() = when (languageCode) {
            "ru" -> "Показывать порядковый номер перед каждым треком в плейлистах и альбомах"
            "fr" -> "Afficher le numéro de chaque titre dans les playlists et albums"
            "ko" -> "플레이리스트와 앨범에서 각 곡 앞에 번호 표시"
            else -> "Show each song’s number before its title in playlists and albums"
        }

    val checkOfflineLicenses: String
        get() = when (languageCode) {
            "ru" -> "Исправить лицензии"
            "fr" -> "Réparer les licences"
            "ko" -> "라이선스 복구"
            else -> "Fix licenses"
        }

    val checkingOfflineLicenses: String
        get() = when (languageCode) {
            "ru" -> "Загружаем заново…"
            "fr" -> "Nouveau téléchargement…"
            "ko" -> "다시 다운로드 중…"
            else -> "Downloading again…"
        }

    fun checkOfflineLicensesWithCount(count: Int): String = "$checkOfflineLicenses ($count)"

    val removeFromPlaylistFailed: String
        get() = when (languageCode) {
            "ru" -> "Не удалось убрать трек из плейлиста."
            "fr" -> "Impossible de retirer le titre de la playlist."
            "ko" -> "플레이리스트에서 곡을 제거하지 못했습니다."
            else -> "Could not remove the song from the playlist."
        }

    val removeFromLibrary: String
        get() = when (languageCode) {
            "ru" -> "Удалить из медиатеки"
            "fr" -> "Retirer de la bibliothèque"
            "ko" -> "보관함에서 제거"
            else -> "Remove from library"
        }

    val removeFromLibraryFailed: String
        get() = when (languageCode) {
            "ru" -> "Не удалось удалить трек из медиатеки."
            "fr" -> "Impossible de retirer le titre de la bibliothèque."
            "ko" -> "보관함에서 곡을 제거하지 못했습니다."
            else -> "Could not remove the song from the library."
        }

    val licenseCheckAlreadyRunning: String
        get() = when (languageCode) {
            "ru" -> "Проверка лицензий уже выполняется. Дождитесь окончания."
            "fr" -> "Une vérification des licences est déjà en cours."
            "ko" -> "라이선스 확인이 이미 진행 중입니다."
            else -> "A license check is already running."
        }

    fun licenseFixNeededLabel(count: Int): String = when (languageCode) {
        "ru" -> "Не хватает лицензий: $count"
        "fr" -> "Licences à réparer : $count"
        "ko" -> "라이선스 복구 필요: ${count}곡"
        else -> if (count == 1) "1 track needs a license fix" else "$count tracks need a license fix"
    }

    val soundEnhancementTitle: String
        get() = when (languageCode) {
            "ru" -> "Улучшение звука"
            "fr" -> "Amélioration du son"
            "ko" -> "사운드 향상"
            else -> "Sound enhancement"
        }

    val soundEqualizerTitle: String
        get() = when (languageCode) {
            "ru" -> "Эквалайзер и тембр"
            "fr" -> "Égaliseur et timbre"
            "ko" -> "이퀄라이저 및 음색"
            else -> "Equalizer & tone"
        }

    val soundEnhancementSubtitle: String
        get() = when (languageCode) {
            "ru" -> "Пресеты и ручная настройка частот на устройстве"
            "fr" -> "Préréglages et réglage fin des fréquences sur l’appareil"
            "ko" -> "기기에서 처리하는 프리셋 및 주파수 세부 조정"
            else -> "Presets and manual tone shaping, processed on this device"
        }

    val detailRestorationTitle: String
        get() = when (languageCode) {
            "ru" -> "Адаптивное улучшение звука"
            "fr" -> "Amélioration adaptative du son"
            "ko" -> "어댑티브 사운드 향상"
            else -> "Adaptive sound enhancer"
        }

    internal fun audioText(en: String, ru: String, fr: String, ko: String) = when (languageCode) {
        "ru" -> ru
        "fr" -> fr
        "ko" -> ko
        else -> en
    }

    fun modeLabel(mode: EnhancementMode) = when (mode) {
        EnhancementMode.OFF -> audioText("Off", "Выкл.", "Désactivé", "끄기")
        EnhancementMode.FULL -> audioText("Full sound", "Объёмное звучание", "Son ample", "풍부한 사운드")
        EnhancementMode.DETAIL -> audioText("Detail restoration", "Восстановление деталей", "Restauration des détails", "디테일 복원")
        EnhancementMode.COMBINED -> audioText("Combined", "Комбинированный режим", "Combiné", "결합 모드")
    }

    fun modeDescription(mode: EnhancementMode) = when (mode) {
        EnhancementMode.OFF -> audioText(
            "Choose a sound profile. You can use the equalizer separately.",
            "Выберите режим звучания. Эквалайзер можно использовать отдельно.",
            "Choisissez un mode sonore. L’égaliseur fonctionne indépendamment.",
            "사운드 모드를 선택하세요. 이퀄라이저는 별도로 사용할 수 있습니다.",
        )
        EnhancementMode.FULL -> audioText(
            "Adds body to bass, brings vocals forward and spreads instruments across the stereo field.",
            "Делает бас плотнее, подчёркивает вокал и расширяет стереосцену.",
            "Renforce les basses, met les voix en avant et élargit la scène stéréo.",
            "저음을 풍부하게 하고 보컬을 강조하며 스테레오 공간을 넓힙니다.",
        )
        EnhancementMode.DETAIL -> audioText(
            "Adds subtle harmonics to tracks with muted highs. Keeps the original stereo width.",
            "Добавляет обертоны, если в записи мало высоких частот. Сохраняет исходную ширину стерео.",
            "Ajoute de légères harmoniques aux aigus atténués et conserve la largeur stéréo d’origine.",
            "고음이 약한 곡에 은은한 배음을 더하고 원래 스테레오 폭을 유지합니다.",
        )
        EnhancementMode.COMBINED -> audioText(
            "Restores treble detail first, then adds bass, vocal clarity and stereo width.",
            "Сначала добавляет детали на высоких частотах, затем усиливает бас, выделяет вокал и расширяет стереосцену.",
            "Ravive les aigus, puis renforce les basses, la clarté des voix et la largeur stéréo.",
            "고음 디테일을 복원한 뒤 저음, 보컬 선명도, 스테레오 폭을 강화합니다.",
        )
    }

    val intensity get() = audioText("Intensity", "Интенсивность", "Intensité", "강도")
    val preserveVolume get() = audioText("Preserve volume", "Сохранять громкость", "Maintenir le volume", "음량 유지")
    val preserveVolumeHint get() = audioText(
        "Keeps perceived volume close to the original. Turn off to allow a little extra loudness.",
        "Сохраняет громкость близкой к оригиналу. Выключите, чтобы звук мог стать чуть громче.",
        "Garde un volume proche de l’original. Désactivez pour permettre un léger gain de volume.",
        "체감 음량을 원음에 가깝게 유지합니다. 끄면 음량이 조금 커질 수 있습니다.",
    )
    val reduceNoise get() = audioText("Adaptive noise reduction", "Адаптивное шумоподавление", "Réduction adaptative du bruit", "적응형 노이즈 감소")
    val reduceNoiseHint get() = audioText(
        "Softens steady, quiet hiss. Leave off for clean recordings.",
        "Снижает тихое фоновое шипение. Для чистых записей лучше оставить выключенным.",
        "Atténue le souffle faible et constant. Laissez désactivé pour les enregistrements propres.",
        "작고 일정한 잡음을 줄입니다. 깨끗한 녹음에서는 꺼 두세요.",
    )
    val advancedSound get() = audioText("Fine tuning", "Тонкая настройка", "Réglages fins", "세부 조정")
    val resetSound get() = audioText("Reset sliders", "Сбросить ползунки", "Réinitialiser les curseurs", "슬라이더 초기화")
    val fullness get() = audioText("Bass fullness", "Плотность баса", "Profondeur des basses", "저음의 풍부함")
    val stereoWidth get() = audioText("Stereo width", "Ширина стерео", "Largeur stéréo", "스테레오 폭")
    val detailLevel get() = audioText("Treble detail", "Детализация ВЧ", "Détail des aigus", "고음 디테일")
    val vocalPresence get() = audioText("Vocal clarity", "Чёткость вокала", "Clarté des voix", "보컬 선명도")
    val noiseLevel get() = audioText("Hiss reduction", "Подавление шипения", "Atténuation du souffle", "잡음 감소량")

    fun soundPresetLabel(preset: SoundEnhancementPreset): String = when (preset) {
        SoundEnhancementPreset.CLARITY -> when (languageCode) {
            "ru" -> "Чёткость"
            "fr" -> "Clarté"
            "ko" -> "선명도"
            else -> "Clarity"
        }
        SoundEnhancementPreset.VOCALS -> when (languageCode) {
            "ru" -> "Вокал"
            "fr" -> "Voix"
            "ko" -> "보컬"
            else -> "Vocals"
        }
        SoundEnhancementPreset.BASS_BOOST -> when (languageCode) {
            "ru" -> "Усиление баса"
            "fr" -> "Renfort des basses"
            "ko" -> "저음 강화"
            else -> "Bass boost"
        }
        SoundEnhancementPreset.OLD_RECORDINGS -> when (languageCode) {
            "ru" -> "Старые записи"
            "fr" -> "Vieux enregistrements"
            "ko" -> "오래된 녹음"
            else -> "Old recordings"
        }
    }

    fun soundPresetDescription(preset: SoundEnhancementPreset): String = when (preset) {
        SoundEnhancementPreset.CLARITY -> when (languageCode) {
            "ru" -> "Мягко подчёркивает присутствие и высокие частоты — звук чище и детальнее."
            "fr" -> "Souligne légèrement la présence et les aigus pour un son plus clair et détaillé."
            "ko" -> "존재감과 고음을 부드럽게 살려 더 깨끗하고 선명한 소리를 만듭니다."
            else -> "Soft presence and air lift for cleaner, more detailed sound."
        }
        SoundEnhancementPreset.VOCALS -> when (languageCode) {
            "ru" -> "Выводит вокал и речевые детали вперёд."
            "fr" -> "Met en avant les voix et les détails parlés."
            "ko" -> "보컬과 말소리 디테일을 앞으로 끌어올립니다."
            else -> "Brings vocals and spoken detail forward."
        }
        SoundEnhancementPreset.BASS_BOOST -> when (languageCode) {
            "ru" -> "Добавляет плотности и удара низким частотам."
            "fr" -> "Donne du poids et de la frappe aux basses."
            "ko" -> "저음에 무게감과 타격감을 더합니다."
            else -> "Adds weight and punch to low frequencies."
        }
        SoundEnhancementPreset.OLD_RECORDINGS -> when (languageCode) {
            "ru" -> "Убирает гул и «коробочность», возвращает присутствие и воздух — помогает старым и глухим записям."
            "fr" -> "Coupe le grondement et la résonance, puis ravive présence et aération — utile pour les vieux enregistrements."
            "ko" -> "웅웅거림과 갇힌 소리를 줄이고 존재감과 공간감을 되살립니다 — 오래되거나 먹먹한 녹음에 유용합니다."
            else -> "Cuts rumble and boxiness, then restores presence and air — useful for older or dull recordings."
        }
    }

    val soundBassBoostLabel: String
        get() = when (languageCode) {
            "ru" -> "Дополнительный бас"
            "fr" -> "Basses supplémentaires"
            "ko" -> "추가 저음"
            else -> "Extra bass"
        }

    val soundClarityBoostLabel: String
        get() = when (languageCode) {
            "ru" -> "Дополнительная чёткость"
            "fr" -> "Clarté supplémentaire"
            "ko" -> "추가 선명도"
            else -> "Extra clarity"
        }

    fun soundEnhancementExtraHint(preset: SoundEnhancementPreset): String = when (languageCode) {
        "ru" -> "Тонкая настройка поверх режима «${soundPresetLabel(preset)}»"
        "fr" -> "Ajustement fin en plus de « ${soundPresetLabel(preset)} »"
        "ko" -> "‘${soundPresetLabel(preset)}’ 위에 세부 조정"
        else -> "Fine-tune on top of “${soundPresetLabel(preset)}”"
    }

    val soundEnhancementNote get() = audioText(
        "Effects work on mono and stereo PCM, including Hi-Res. Each method limits peaks.",
        "Эффекты работают с моно и стерео PCM, включая Hi-Res. В обоих режимах есть ограничение пиков.",
        "Les effets traitent le PCM mono et stéréo, y compris Hi-Res. Chaque mode limite les crêtes.",
        "고해상도를 포함한 모노 및 스테레오 PCM에 효과를 적용합니다. 각 모드에서 피크를 제어합니다.",
    )

    val cloudRemovalWarning: String
        get() = when (languageCode) {
            "ru" -> "Удалить песню из Apple Music на всех синхронизированных устройствах? Загрузки сохранятся."
            "fr" -> "Supprimer ce morceau d’Apple Music sur tous les appareils synchronisés ? Les téléchargements resteront."
            "ko" -> "동기화된 모든 기기의 Apple Music에서 이 곡을 삭제할까요? 다운로드는 유지됩니다."
            else -> "Remove this song from Apple Music on all synced devices? Local downloads will stay."
        }

    val signOutAll: String
        get() = when (languageCode) {
            "ru" -> "Выйти из веб- и нативного аккаунтов"
            "fr" -> "Déconnecter les sessions web et native"
            "ko" -> "웹 및 네이티브 세션 모두 로그아웃"
            else -> "Sign out of web and native sessions"
        }

    val indexRecovery: String
        get() = when (languageCode) {
            "ru" -> "Не удалось прочитать список загрузок. Изменения приостановлены для защиты файлов."
            "fr" -> "Lecture des téléchargements impossible. Modifications suspendues pour protéger vos fichiers."
            "ko" -> "다운로드를 읽을 수 없어 파일 보호를 위해 변경을 중지했습니다."
            else -> "Downloads could not be read. Changes are paused to protect your files."
        }

    val upgradeDownload: String
        get() = when (languageCode) {
            "ru" -> "Улучшить качество по настройкам загрузок"
            "fr" -> "Améliorer selon les réglages de téléchargement"
            "ko" -> "다운로드 설정으로 음질 개선 시도"
            else -> "Try higher quality using download settings"
        }

    val effectStrength: String
        get() = when (languageCode) {
            "ru" -> "Сила эффекта"
            "fr" -> "Intensité de l’effet"
            "ko" -> "효과 강도"
            else -> "Effect strength"
        }

    val rumbleCut: String
        get() = when (languageCode) {
            "ru" -> "Срез гула · 75 Гц"
            "fr" -> "Couper le grondement · 75 Hz"
            "ko" -> "저음 잡음 제거 · 75 Hz"
            else -> "Cut rumble · 75 Hz"
        }

    val airLift: String
        get() = when (languageCode) {
            "ru" -> "Поднять высокие частоты"
            "fr" -> "Renforcer les aigus"
            "ko" -> "고음 강조"
            else -> "Lift treble"
        }

    val hissReduction: String
        get() = when (languageCode) {
            "ru" -> "Подавить тихое шипение"
            "fr" -> "Réduire le souffle faible"
            "ko" -> "약한 히스 잡음 감소"
            else -> "Reduce quiet hiss"
        }

    val compareDry: String
        get() = when (languageCode) {
            "ru" -> "Сравнить с оригиналом"
            "fr" -> "Comparer avec l’original"
            "ko" -> "원본과 비교"
            else -> "Compare with original"
        }

    val compareDryHint: String
        get() = when (languageCode) {
            "ru" -> "При близкой громкости · сбросится при выходе"
            "fr" -> "À volume similaire · réinitialisé en quittant"
            "ko" -> "비슷한 음량으로 재생 · 화면을 나가면 해제"
            else -> "At similar volume · resets when you leave"
        }

    val compareDryActive: String
        get() = when (languageCode) {
            "ru" -> "Оригинал"
            "fr" -> "Original"
            "ko" -> "원본"
            else -> "Original"
        }

    val unknownOutput: String
        get() = when (languageCode) {
            "ru" -> "Неизвестно"
            "fr" -> "Inconnu"
            "ko" -> "알 수 없음"
            else -> "Unknown"
        }

    val effectBypass: String
        get() = when (languageCode) {
            "ru" -> "Без обработки"
            "fr" -> "Désactivé"
            "ko" -> "효과 없음"
            else -> "Bypassed"
        }

    val outputDisclaimer: String
        get() = when (languageCode) {
            "ru" -> "AudioTrack показывает выход приложения. Формат после обработки Android или Bluetooth неизвестен."
            "fr" -> "AudioTrack indique la sortie de l’application. Format final après Android ou Bluetooth inconnu."
            "ko" -> "AudioTrack은 앱 출력입니다. Android 또는 Bluetooth 처리 후 최종 형식은 알 수 없습니다."
            else -> "AudioTrack shows the app output. Final device format after Android or Bluetooth processing is unknown."
        }

    // ── Sync progress & timestamps ───────────────────────────────
    val syncingLibraryLabel: String
        get() = when (languageCode) {
            "ru" -> "Синхронизация медиатеки…"
            "fr" -> "Synchronisation de la bibliothèque…"
            "ko" -> "보관함 동기화 중…"
            else -> "Syncing library…"
        }

    fun syncingPlaylistLabel(title: String): String = when (languageCode) {
        "ru" -> "Синхронизация «$title»…"
        "fr" -> "Synchronisation de « $title »…"
        "ko" -> "‘$title’ 동기화 중…"
        else -> "Syncing “$title”…"
    }

    val syncNotificationChannel: String
        get() = when (languageCode) {
            "ru" -> "Синхронизация медиатеки"
            "fr" -> "Synchronisation de la bibliothèque"
            "ko" -> "보관함 동기화"
            else -> "Library sync"
        }

    val syncNotificationTitle: String
        get() = when (languageCode) {
            "ru" -> "Синхронизация Sonora"
            "fr" -> "Synchronisation Sonora"
            "ko" -> "Sonora 동기화"
            else -> "Syncing Sonora"
        }

    fun formatLastSynced(timestampMs: Long?, nowMs: Long = System.currentTimeMillis()): String? {
        if (timestampMs == null || timestampMs <= 0L) return null
        val locale = when (languageCode) {
            "ru" -> Locale.forLanguageTag("ru")
            "fr" -> Locale.FRENCH
            "ko" -> Locale.KOREAN
            else -> Locale.ENGLISH
        }
        val calNow = java.util.Calendar.getInstance().apply { timeInMillis = nowMs }
        val calThen = java.util.Calendar.getInstance().apply { timeInMillis = timestampMs }
        val sameDay = calNow.get(java.util.Calendar.YEAR) == calThen.get(java.util.Calendar.YEAR) &&
            calNow.get(java.util.Calendar.DAY_OF_YEAR) == calThen.get(java.util.Calendar.DAY_OF_YEAR)
        val calYesterday = java.util.Calendar.getInstance().apply {
            timeInMillis = nowMs
            add(java.util.Calendar.DAY_OF_YEAR, -1)
        }
        val yesterday = calYesterday.get(java.util.Calendar.YEAR) == calThen.get(java.util.Calendar.YEAR) &&
            calYesterday.get(java.util.Calendar.DAY_OF_YEAR) == calThen.get(java.util.Calendar.DAY_OF_YEAR)
        val timeText = java.text.SimpleDateFormat("HH:mm", locale).format(java.util.Date(timestampMs))
        val dateText = java.text.SimpleDateFormat("d MMM, HH:mm", locale).format(java.util.Date(timestampMs))
        return when {
            sameDay -> when (languageCode) {
                "ru" -> "Синхр. сегодня, $timeText"
                "fr" -> "Synchro aujourd’hui, $timeText"
                "ko" -> "오늘 $timeText 동기화"
                else -> "Synced today, $timeText"
            }
            yesterday -> when (languageCode) {
                "ru" -> "Синхр. вчера, $timeText"
                "fr" -> "Synchro hier, $timeText"
                "ko" -> "어제 $timeText 동기화"
                else -> "Synced yesterday, $timeText"
            }
            else -> when (languageCode) {
                "ru" -> "Синхр. $dateText"
                "fr" -> "Synchro le $dateText"
                "ko" -> "$dateText 동기화"
                else -> "Synced $dateText"
            }
        }
    }

    // ── Library Songs counts & download filter ───────────────────
    fun songsOfflineSummary(total: Int, offline: Int): String = when (languageCode) {
        "ru" -> "${trackCountText(total)} · $offline офлайн"
        "fr" -> "${trackCountText(total)} · $offline hors ligne"
        "ko" -> "${trackCountText(total)} · 오프라인 $offline"
        else -> "${trackCountText(total)} · $offline offline"
    }

    fun songDownloadFilterLabel(filter: SongDownloadFilter): String = when (filter) {
        SongDownloadFilter.ALL -> when (languageCode) {
            "ru" -> "Все"
            "fr" -> "Tous"
            "ko" -> "전체"
            else -> "All"
        }
        SongDownloadFilter.DOWNLOADED -> when (languageCode) {
            "ru" -> "Загруженные"
            "fr" -> "Téléchargés"
            "ko" -> "다운로드됨"
            else -> "Downloaded"
        }
        SongDownloadFilter.NOT_DOWNLOADED -> when (languageCode) {
            "ru" -> "Не загруженные"
            "fr" -> "Non téléchargés"
            "ko" -> "미다운로드"
            else -> "Not downloaded"
        }
    }

    val noDownloadedSongsTitle: String
        get() = when (languageCode) {
            "ru" -> "Нет загруженных песен"
            "fr" -> "Aucun titre téléchargé"
            "ko" -> "다운로드된 노래 없음"
            else -> "No downloaded songs"
        }

    val noDownloadedSongsMessage: String
        get() = when (languageCode) {
            "ru" -> "Скачайте треки, чтобы они появились в этом фильтре и были доступны офлайн."
            "fr" -> "Téléchargez des titres pour les voir ici et les écouter hors ligne."
            "ko" -> "오프라인으로 들을 수 있도록 노래를 다운로드하면 여기에 표시됩니다."
            else -> "Download songs to see them here and listen offline."
        }

    val allSongsDownloadedTitle: String
        get() = when (languageCode) {
            "ru" -> "Все песни уже загружены"
            "fr" -> "Tous les titres sont déjà téléchargés"
            "ko" -> "모든 노래가 이미 다운로드됨"
            else -> "All songs are downloaded"
        }

    val allSongsDownloadedMessage: String
        get() = when (languageCode) {
            "ru" -> "Все песни в вашей медиатеке доступны офлайн."
            "fr" -> "Tous les titres de votre bibliothèque sont disponibles hors ligne."
            "ko" -> "보관함의 모든 노래를 오프라인에서 재생할 수 있습니다."
            else -> "Every song in your library is already available offline."
        }

    val showAllSongs: String
        get() = when (languageCode) {
            "ru" -> "Показать все"
            "fr" -> "Tout afficher"
            "ko" -> "전체 보기"
            else -> "Show all"
        }

    // ── Material 3 Expressive dynamic colors & chrome tint ───────
    val dynamicColorStyleTitle: String
        get() = when (languageCode) {
            "ru" -> "Стиль Material 3 Expressive"
            "fr" -> "Style Material 3 Expressive"
            "ko" -> "Material 3 Expressive 스타일"
            else -> "Material 3 Expressive style"
        }

    fun dynamicColorStyleLabel(style: DynamicColorStyle): String = when (style) {
        DynamicColorStyle.EXPRESSIVE -> when (languageCode) {
            "ru" -> "Выразительный"
            "fr" -> "Expressif"
            "ko" -> "익스프레시브"
            else -> "Expressive"
        }
        DynamicColorStyle.TONAL -> when (languageCode) {
            "ru" -> "Сбалансированный"
            "fr" -> "Tonal"
            "ko" -> "토널"
            else -> "Tonal"
        }
        DynamicColorStyle.VIBRANT -> when (languageCode) {
            "ru" -> "Насыщенный"
            "fr" -> "Vibrant"
            "ko" -> "선명하게"
            else -> "Vibrant"
        }
        DynamicColorStyle.MONOCHROME -> when (languageCode) {
            "ru" -> "Монохром"
            "fr" -> "Monochrome"
            "ko" -> "모노크롬"
            else -> "Monochrome"
        }
    }

    fun dynamicColorStyleHint(style: DynamicColorStyle): String = when (style) {
        DynamicColorStyle.EXPRESSIVE -> when (languageCode) {
            "ru" -> "Яркие акценты и контрастная дополнительная палитра Material 3 Expressive."
            "fr" -> "Accents vifs et teintes tertiaires contrastées Material 3 Expressive."
            "ko" -> "풍부한 강조색과 대비되는 보조 팔레트를 사용하는 Material 3 Expressive 스타일."
            else -> "Playful chroma and contrasting tertiary accents in Material 3 Expressive style."
        }
        DynamicColorStyle.TONAL -> when (languageCode) {
            "ru" -> "Спокойная стандартная палитра Material You."
            "fr" -> "Palette Material You standard et équilibrée."
            "ko" -> "차분하고 균형 잡힌 기본 Material You 팔레트."
            else -> "Balanced standard Material You tonal palette."
        }
        DynamicColorStyle.VIBRANT -> when (languageCode) {
            "ru" -> "Максимально сочные акценты и тонированные поверхности."
            "fr" -> "Couleurs d’accent très riches et surfaces teintées."
            "ko" -> "강조색과 표면 색조의 채도를 높인 생생한 팔레트."
            else -> "Bold, high-chroma accents and richer tinted containers."
        }
        DynamicColorStyle.MONOCHROME -> when (languageCode) {
            "ru" -> "Спокойная нейтральная палитра без лишних цветов."
            "fr" -> "Palette neutre et sobre à faible saturation."
            "ko" -> "채도를 낮춘 차분한 무채색 팔레트."
            else -> "Minimal low-saturation palette for a quiet studio look."
        }
    }

    val expressivePaletteTitle: String
        get() = when (languageCode) {
            "ru" -> "Акцентный цвет (без обоев)"
            "fr" -> "Couleur d’accent (hors fond d’écran)"
            "ko" -> "기본 강조색 (배경화면 미사용 시)"
            else -> "Accent palette (when wallpaper color is off)"
        }

    fun expressiveSeedLabel(palette: ExpressiveSeedPalette): String = when (palette) {
        ExpressiveSeedPalette.SONORA -> "Sonora"
        ExpressiveSeedPalette.CORAL -> when (languageCode) {
            "ru" -> "Коралл"
            "fr" -> "Corail"
            "ko" -> "코랄"
            else -> "Coral"
        }
        ExpressiveSeedPalette.VIOLET -> when (languageCode) {
            "ru" -> "Фиолет"
            "fr" -> "Violet"
            "ko" -> "바이올렛"
            else -> "Violet"
        }
        ExpressiveSeedPalette.OCEAN -> when (languageCode) {
            "ru" -> "Океан"
            "fr" -> "Océan"
            "ko" -> "오션"
            else -> "Ocean"
        }
        ExpressiveSeedPalette.EMERALD -> when (languageCode) {
            "ru" -> "Изумруд"
            "fr" -> "Émeraude"
            "ko" -> "에메랄드"
            else -> "Emerald"
        }
        ExpressiveSeedPalette.AMBER -> when (languageCode) {
            "ru" -> "Янтарь"
            "fr" -> "Ambre"
            "ko" -> "앰버"
            else -> "Amber"
        }
    }

    val chromeDynamicColorTitle: String
        get() = when (languageCode) {
            "ru" -> "Динамический цвет мини-плеера и нижней панели"
            "fr" -> "Couleur dynamique du mini-lecteur et de la barre"
            "ko" -> "미니 플레이어 및 하단 바 다이내믹 컬러"
            else -> "Miniplayer & bottom bar dynamic color"
        }

    val chromeDynamicColorSubtitle: String
        get() = when (languageCode) {
            "ru" -> "Тонировать мини-плеер и плавающую навигацию в динамический акцент"
            "fr" -> "Teinter le mini-lecteur et la barre flottante avec la couleur dynamique"
            "ko" -> "미니 플레이어와 하단 내비게이션 바에 다이내믹 컬러 색조 적용"
            else -> "Tint the miniplayer and floating navigation bar with the active dynamic palette"
        }

    val chromeDynamicColorPercentLabel: String
        get() = when (languageCode) {
            "ru" -> "Интенсивность цвета"
            "fr" -> "Intensité de la couleur"
            "ko" -> "색상 적용 비율"
            else -> "Color intensity"
        }

    // ── Reorganized Settings hub categories ──────────────────────
    val settingsCategoryAccount: String
        get() = when (languageCode) {
            "ru" -> "Аккаунт и регион"
            "fr" -> "Compte et région"
            "ko" -> "계정 및 지역"
            else -> "Account & Region"
        }

    val settingsCategoryAppearance: String
        get() = when (languageCode) {
            "ru" -> "Оформление и цвета"
            "fr" -> "Apparence et couleurs"
            "ko" -> "외관 및 색상"
            else -> "Appearance & Colors"
        }

    val settingsCategoryAudio: String
        get() = when (languageCode) {
            "ru" -> "Звук и качество"
            "fr" -> "Audio et amélioration"
            "ko" -> "오디오 및 음질 향상"
            else -> "Audio & Sound"
        }

    val settingsCategoryLibrary: String
        get() = when (languageCode) {
            "ru" -> "Медиатека и плейлисты"
            "fr" -> "Bibliothèque et playlists"
            "ko" -> "보관함 및 플레이리스트"
            else -> "Library & Playlists"
        }

    val settingsGroupNowPlaying: String
        get() = when (languageCode) {
            "ru" -> "Экран плеера"
            "fr" -> "Lecteur plein écran"
            "ko" -> "지금 재생 중 화면"
            else -> "Now Playing"
        }

    val settingsGroupAppAndLanguage: String
        get() = when (languageCode) {
            "ru" -> "Значок и язык"
            "fr" -> "Icône et langue"
            "ko" -> "앱 아이콘 및 언어"
            else -> "App Icon & Language"
        }

    val settingsGroupAudioQuality: String
        get() = when (languageCode) {
            "ru" -> "Качество аудио"
            "fr" -> "Qualité audio"
            "ko" -> "오디오 음질"
            else -> "Audio Quality"
        }

    val settingsGroupDynamicColors: String
        get() = when (languageCode) {
            "ru" -> "Динамические цвета и панели"
            "fr" -> "Couleurs dynamiques et barres"
            "ko" -> "다이내믹 컬러 및 하단 바"
            else -> "Dynamic Colors & Bars"
        }

    val appearancePreviewTitle: String
        get() = when (languageCode) {
            "ru" -> "Предпросмотр экранов"
            "fr" -> "Aperçu des écrans"
            "ko" -> "화면 미리보기"
            else -> "Live screen preview"
        }

    val appearancePreviewPlayer: String
        get() = when (languageCode) {
            "ru" -> "Плеер"
            "fr" -> "Lecteur"
            "ko" -> "플레이어"
            else -> "Player"
        }

    fun licenseCheckResult(requested: Int, failed: Int): String {
        val ready = requested - failed
        return when (languageCode) {
            "ru" -> if (requested == 0) "Среди загрузок нет треков без офлайн-лицензии."
                else "Доступно офлайн — $ready. Нужен интернет — $failed."
            "fr" -> if (requested == 0) "Aucune licence à récupérer pour les titres téléchargés."
                else "$ready hors ligne · $failed avec connexion requise"
            "ko" -> if (requested == 0) "다운로드한 곡에 누락된 라이선스가 없습니다."
                else "오프라인 재생 가능 ${ready}곡 · 인터넷 연결 필요 ${failed}곡"
            else -> if (requested == 0) "No missing licenses found among downloaded tracks."
                else "$ready now offline · $failed still need internet"
        }
    }

    val offlineLicenseDownloadFailed: String
        get() = when (languageCode) {
            "ru" -> "Ни для одного из доступных вариантов не удалось получить офлайн-лицензию."
            "fr" -> "Aucune qualité disponible n’a obtenu de licence hors ligne."
            "ko" -> "사용 가능한 모든 음질에서 오프라인 라이선스를 받지 못했습니다."
            else -> "None of the available versions could be licensed for offline playback."
        }

    val retryOfflineLicense: String
        get() = when (languageCode) {
            "ru" -> "Исправить лицензию"
            "fr" -> "Réparer la licence"
            "ko" -> "라이선스 복구"
            else -> "Fix license"
        }

    val offlineLicenseUnavailable: String
        get() = when (languageCode) {
            "ru" -> "Не удалось получить офлайн-лицензию. Аудио сохранено, но для воспроизведения нужен интернет."
            "fr" -> "Licence hors ligne indisponible. Le titre reste enregistré, mais sa lecture nécessite Internet."
            "ko" -> "오프라인 라이선스를 받지 못했습니다. 저장된 곡을 재생하려면 인터넷에 연결하세요."
            else -> "Couldn’t get an offline license. The audio is still saved and needs internet to play."
        }

    val playlistStartTitle: String
        get() = when (languageCode) {
            "ru" -> "При открытии плейлиста"
            "fr" -> "À l’ouverture d’une playlist"
            "ko" -> "플레이리스트를 열 때"
            else -> "When opening a playlist"
        }

    fun playlistStartLabel(mode: PlaylistStart): String = when (mode) {
        PlaylistStart.PLAYING -> when (languageCode) {
            "ru" -> "К текущему треку"
            "fr" -> "Titre en cours"
            "ko" -> "현재 재생 중인 곡"
            else -> "Now playing"
        }
        PlaylistStart.LAST_POSITION -> when (languageCode) {
            "ru" -> "К последней позиции"
            "fr" -> "Dernière position"
            "ko" -> "마지막 위치"
            else -> "Last position"
        }
        PlaylistStart.BEGINNING -> when (languageCode) {
            "ru" -> "В начало плейлиста"
            "fr" -> "Début de la playlist"
            "ko" -> "플레이리스트 처음"
            else -> "Beginning of playlist"
        }
    }

    val jumpToPlaying: String
        get() = when (languageCode) {
            "ru" -> "Перейти к текущему треку"
            "fr" -> "Aller au titre en cours"
            "ko" -> "현재 재생 중인 곡으로 이동"
            else -> "Jump to the playing song"
        }

    fun themeLabel(mode: ThemeMode): String = when (mode) {
        ThemeMode.SYSTEM -> themeSystem
        ThemeMode.LIGHT -> themeLight
        ThemeMode.DARK -> themeDark
    }

    fun progressBarStyleLabel(style: PlayerProgressBarStyle): String = when (style) {
        PlayerProgressBarStyle.SLIDER -> progressStyleSlider
        PlayerProgressBarStyle.LINEAR -> progressStyleLinear
        PlayerProgressBarStyle.WAVY -> progressStyleWavy
        PlayerProgressBarStyle.BOLD -> progressStyleBold
        PlayerProgressBarStyle.SEGMENTED -> progressStyleSegmented
        PlayerProgressBarStyle.DOTTED -> progressStyleDotted
        PlayerProgressBarStyle.WAVEFORM -> when (languageCode) {
            "ru" -> "Аудиоволна"
            "fr" -> "Forme d’onde"
            "ko" -> "파형"
            else -> "Waveform"
        }
        PlayerProgressBarStyle.CAPSULE -> when (languageCode) {
            "ru" -> "Капсула"
            "fr" -> "Capsule"
            "ko" -> "캡슐"
            else -> "Capsule"
        }
        PlayerProgressBarStyle.HARMONIC -> when (languageCode) {
            "ru" -> "Гармоника"
            "fr" -> "Harmonique"
            "ko" -> "하모닉"
            else -> "Harmonic"
        }
        PlayerProgressBarStyle.SPECTRUM -> when (languageCode) {
            "ru" -> "Эквалайзер"
            "fr" -> "Égaliseur"
            "ko" -> "이퀄라이저"
            else -> "Equalizer"
        }
    }

    val progressPassedEffectTitle: String
        get() = when (languageCode) {
            "ru" -> "Анимация пройденной части"
            "fr" -> "Animation de la partie jouée"
            "ko" -> "재생된 구간 애니메이션"
            else -> "Elapsed track animation"
        }

    val progressPassedEffectSubtitle: String
        get() = when (languageCode) {
            "ru" -> "Мягко анимирует уже проигранную часть шкалы в полноэкранном плеере и миниплеере. Уведомление-плеер рисуется самой системой Android, поэтому эффект работает только в приложении."
            "fr" -> "Anime discrètement la partie déjà lue de la barre dans le lecteur plein écran et le mini-lecteur. Android gère lui-même le lecteur de notification, l’effet ne s’applique donc que dans l’application."
            "ko" -> "전체 화면 플레이어와 미니플레이어의 지나간 진행 바 구간에 은은한 효과를 적용합니다. 알림 플레이어는 Android 시스템이 직접 그리므로 앱 내에서만 적용됩니다."
            else -> "Subtly animate the played portion of the progress bar in the fullscreen player and miniplayer. Android renders the notification player itself, so custom effects apply only inside the app."
        }

    val popularTrackLabel: String
        get() = when (languageCode) {
            "ru" -> "Популярный"
            "fr" -> "Populaire"
            "ko" -> "인기"
            else -> "Popular"
        }

    val reorderSongs: String
        get() = when (languageCode) {
            "ru" -> "Изменить порядок"
            "fr" -> "Réorganiser les titres"
            "ko" -> "곡 순서 변경"
            else -> "Reorder songs"
        }

    val reorderSongsHint: String
        get() = when (languageCode) {
            "ru" -> "Перетаскивайте за полоски или используйте стрелки"
            "fr" -> "Glissez la poignée ou utilisez les flèches"
            "ko" -> "손잡이를 끌거나 화살표로 이동"
            else -> "Drag handle or use arrows"
        }

    val resetTrackOrder: String
        get() = when (languageCode) {
            "ru" -> "Сбросить свой порядок"
            "fr" -> "Réinitialiser l’ordre"
            "ko" -> "사용자 지정 순서 초기화"
            else -> "Reset custom order"
        }

    val playlistOrderSavedCloud: String
        get() = when (languageCode) {
            "ru" -> "Порядок треков обновлён."
            "fr" -> "Ordre de la playlist mis à jour."
            "ko" -> "플레이리스트 순서가 업데이트되었습니다."
            else -> "Playlist order updated."
        }

    val playlistOrderSavedLocal: String
        get() = when (languageCode) {
            "ru" -> "Порядок сохранён в Sonora."
            "fr" -> "Ordre enregistré dans Sonora."
            "ko" -> "Sonora에 순서가 저장되었습니다."
            else -> "Order saved in Sonora."
        }

    val playlistOrderResetNotice: String
        get() = when (languageCode) {
            "ru" -> "Пользовательский порядок сброшен."
            "fr" -> "Ordre personnalisé réinitialisé."
            "ko" -> "사용자 지정 순서가 초기화되었습니다."
            else -> "Custom playlist order reset."
        }

    fun progressPassedEffectLabel(effect: ProgressBarPassedEffect): String = when (effect) {
        ProgressBarPassedEffect.NONE -> when (languageCode) {
            "ru" -> "Выкл."
            "fr" -> "Désactivé"
            "ko" -> "끄기"
            else -> "Off"
        }
        ProgressBarPassedEffect.SHIMMER -> when (languageCode) {
            "ru" -> "Сияние"
            "fr" -> "Reflet"
            "ko" -> "은은한 빛"
            else -> "Shimmer"
        }
        ProgressBarPassedEffect.COLOR_FLOW -> when (languageCode) {
            "ru" -> "Перелив"
            "fr" -> "Flux couleur"
            "ko" -> "색상 흐름"
            else -> "Color flow"
        }
        ProgressBarPassedEffect.SPARKLE -> when (languageCode) {
            "ru" -> "Искры"
            "fr" -> "Éclats"
            "ko" -> "반짝임"
            else -> "Sparkle"
        }
    }

    fun languageDisplayName(lang: AppLanguage, systemResolved: AppLanguage): String = when (lang) {
        AppLanguage.SYSTEM -> "$languageSystemDefault (${systemResolved.nativeName})"
        else -> lang.nativeName
    }

    fun songSortLabel(option: SongSortOption): String = when (option) {
        SongSortOption.DEFAULT -> sortDefault
        SongSortOption.DATE_ADDED_DESC -> when (languageCode) {
            "ru" -> "Дата добавления (новые)"
            "fr" -> "Date d'ajout (récent)"
            "ko" -> "추가된 날짜 (최신순)"
            else -> "Date Added (Newest)"
        }
        SongSortOption.DATE_ADDED_ASC -> when (languageCode) {
            "ru" -> "Дата добавления (старые)"
            "fr" -> "Date d'ajout (ancien)"
            "ko" -> "추가된 날짜 (오래된순)"
            else -> "Date Added (Oldest)"
        }
        SongSortOption.TITLE_ASC -> when (languageCode) {
            "ru" -> "Название (А–Я)"
            "fr" -> "Titre (A–Z)"
            "ko" -> "제목 (가나다순)"
            else -> "Title (A–Z)"
        }
        SongSortOption.TITLE_DESC -> when (languageCode) {
            "ru" -> "Название (Я–А)"
            "fr" -> "Titre (Z–A)"
            "ko" -> "제목 (역순)"
            else -> "Title (Z–A)"
        }
        SongSortOption.ARTIST_ASC -> "$sortArtist (A–Z)"
        SongSortOption.ALBUM_ASC -> "$sortAlbum (A–Z)"
    }

    fun playlistSortLabel(option: PlaylistSortOption): String = when (option) {
        PlaylistSortOption.RECENTLY_ADDED -> sortDefault
        PlaylistSortOption.LAST_MODIFIED_DESC -> when (languageCode) {
            "ru" -> "Изменено (сначала новые)"
            "fr" -> "Modifié (récent)"
            "ko" -> "최근 수정 (최신순)"
            else -> "Last Modified (Newest)"
        }
        PlaylistSortOption.LAST_MODIFIED_ASC -> when (languageCode) {
            "ru" -> "Изменено (сначала старые)"
            "fr" -> "Modifié (ancien)"
            "ko" -> "최근 수정 (오래된순)"
            else -> "Last Modified (Oldest)"
        }
        PlaylistSortOption.DATE_ADDED_DESC -> when (languageCode) {
            "ru" -> "Дата добавления (новые)"
            "fr" -> "Date d'ajout (récent)"
            "ko" -> "추가된 날짜 (최신순)"
            else -> "Date Added (Newest)"
        }
        PlaylistSortOption.DATE_ADDED_ASC -> when (languageCode) {
            "ru" -> "Дата добавления (старые)"
            "fr" -> "Date d'ajout (ancien)"
            "ko" -> "추가된 날짜 (오래된순)"
            else -> "Date Added (Oldest)"
        }
        PlaylistSortOption.TITLE_ASC -> when (languageCode) {
            "ru" -> "Название (А–Я)"
            "fr" -> "Titre (A–Z)"
            "ko" -> "제목 (가나다순)"
            else -> "Title (A–Z)"
        }
        PlaylistSortOption.TITLE_DESC -> when (languageCode) {
            "ru" -> "Название (Я–А)"
            "fr" -> "Titre (Z–A)"
            "ko" -> "제목 (역순)"
            else -> "Title (Z–A)"
        }
        PlaylistSortOption.TRACK_COUNT_DESC -> when (languageCode) {
            "ru" -> "Больше всего треков"
            "fr" -> "Plus de titres"
            "ko" -> "곡 수 많은 순"
            else -> "Most Tracks"
        }
    }

    fun albumSortLabel(option: AlbumSortOption): String = when (option) {
        AlbumSortOption.RECENTLY_ADDED -> sortDefault
        AlbumSortOption.DATE_ADDED_DESC -> when (languageCode) {
            "ru" -> "Дата добавления (новые)"
            "fr" -> "Date d'ajout (récent)"
            "ko" -> "추가된 날짜 (최신순)"
            else -> "Date Added (Newest)"
        }
        AlbumSortOption.DATE_ADDED_ASC -> when (languageCode) {
            "ru" -> "Дата добавления (старые)"
            "fr" -> "Date d'ajout (ancien)"
            "ko" -> "추가된 날짜 (오래된순)"
            else -> "Date Added (Oldest)"
        }
        AlbumSortOption.TITLE_ASC -> when (languageCode) {
            "ru" -> "Название (А–Я)"
            "fr" -> "Titre (A–Z)"
            "ko" -> "제목 (가나다순)"
            else -> "Title (A–Z)"
        }
        AlbumSortOption.ARTIST_ASC -> "$sortArtist (A–Z)"
        AlbumSortOption.RELEASE_DATE_DESC -> when (languageCode) {
            "ru" -> "Дата выхода (новые)"
            "fr" -> "Sortie la plus récente"
            "ko" -> "발매일 (최신순)"
            else -> "Newest Release"
        }
        AlbumSortOption.RELEASE_DATE_ASC -> when (languageCode) {
            "ru" -> "Дата выхода (старые)"
            "fr" -> "Sortie la plus ancienne"
            "ko" -> "발매일 (오래된순)"
            else -> "Oldest Release"
        }
    }

    fun audioQualityLabel(quality: AudioQuality): String = when (quality) {
        AudioQuality.LOW -> when (languageCode) {
            "ru" -> "Экономия трафика"
            "fr" -> "Haute efficacité"
            "ko" -> "고효율"
            else -> "High Efficiency"
        }
        AudioQuality.STANDARD -> qualityStandardLabel
        AudioQuality.HIGH -> qualityHighLabel
        AudioQuality.LOSSLESS -> qualityLosslessLabel
        AudioQuality.HI_RES_LOSSLESS -> qualityHiResLabel
    }

    fun audioQualityDetail(quality: AudioQuality): String = when (quality) {
        AudioQuality.LOW -> when (languageCode) {
            "ru" -> "HE-AAC · 64 кбит/с · минимальный расход трафика"
            "fr" -> "HE-AAC · 64 kbps · consommation minimale"
            "ko" -> "HE-AAC · 64 kbps · 최소 데이터 사용"
            else -> "HE-AAC · 64 kbps · lowest data usage"
        }
        AudioQuality.STANDARD -> qualityStandardDetail
        AudioQuality.HIGH -> qualityHighDetail
        AudioQuality.LOSSLESS -> qualityLosslessDetail
        AudioQuality.HI_RES_LOSSLESS -> qualityHiResDetail
    }

    fun subscriptionLabel(type: String): String = when (type.lowercase()) {
        "active" -> subActive
        "inactive" -> subInactive
        "individual" -> subIndividual
        "family" -> subFamily
        "student" -> subStudent
        "" -> subNotReported
        else -> type.replaceFirstChar { it.uppercase() }
    }

    fun channelsText(channels: Int): String = when (channels) {
        1 -> channelMono
        2 -> channelStereo
        else -> when (languageCode) {
            "ru" -> "$channels кан."
            "fr" -> "$channels canaux"
            "ko" -> "${channels}채널"
            else -> "$channels channels"
        }
    }

    fun noResultsFor(term: String): String = when (languageCode) {
        "ru" -> "Нет результатов для «$term»"
        "fr" -> "Aucun résultat pour « $term »"
        "ko" -> "\"$term\"에 대한 검색 결과가 없습니다"
        else -> "No results for \"$term\""
    }

    fun findInNamedPlaylist(title: String): String = when (languageCode) {
        "ru" -> "Найти в «$title»"
        "fr" -> "Trouver dans « $title »"
        "ko" -> "\"$title\"에서 찾기"
        else -> "Find in \"$title\""
    }

    fun updateAvailableTitle(version: String): String = when (languageCode) {
        "ru" -> "Доступно обновление: v$version"
        "fr" -> "Mise à jour disponible : v$version"
        "ko" -> "업데이트 가능: v$version"
        else -> "Update available: v$version"
    }

    fun downloadingVersionTitle(version: String): String = when (languageCode) {
        "ru" -> "Загрузка v$version"
        "fr" -> "Téléchargement v$version"
        "ko" -> "v$version 다운로드 중"
        else -> "Downloading v$version"
    }

    fun readyToInstallVersion(version: String): String = when (languageCode) {
        "ru" -> "Готово к установке v$version"
        "fr" -> "Prêt à installer v$version"
        "ko" -> "v$version 설치 준비 완료"
        else -> "Ready to install v$version"
    }

    fun savedCountSummary(count: Int, sizeText: String): String = when (languageCode) {
        "ru" -> "$count сохр. · $sizeText"
        "fr" -> "$count enregistrés · $sizeText"
        "ko" -> "${count}곡 저장됨 · $sizeText"
        else -> "$count $downloadsSubtitleSaved · $sizeText"
    }

    fun removeAllDownloadsConfirmText(count: Int, sizeText: String): String = when (languageCode) {
        "ru" -> "Удалить все загруженные треки ($count, $sizeText) и их офлайн-тексты с этого устройства?"
        "fr" -> "Supprimer tous les titres téléchargés ($count, $sizeText) et leurs paroles hors ligne de cet appareil ?"
        "ko" -> "이 기기에서 다운로드한 노래 ${count}곡($sizeText)과 오프라인 가사를 모두 삭제할까요?"
        else -> "Delete all $count downloaded song${if (count == 1) "" else "s"} ($sizeText) and their offline lyrics from this device?"
    }

    fun trackCountText(count: Int): String = when (languageCode) {
        "ru" -> {
            val mod100 = kotlin.math.abs(count) % 100
            val mod10 = mod100 % 10
            val word = when {
                mod100 in 11..14 -> "треков"
                mod10 == 1 -> "трек"
                mod10 in 2..4 -> "трека"
                else -> "треков"
            }
            "$count $word"
        }
        "fr" -> if (count == 1) "1 titre" else "$count titres"
        "ko" -> "${count}곡"
        else -> if (count == 1) "1 track" else "$count $tracksWord"
    }

    val playlistSearchPlaceholder: String
        get() = when (languageCode) {
            "ru" -> "Поиск в плейлисте"
            "fr" -> "Rechercher dans la playlist"
            "ko" -> "플레이리스트 검색"
            else -> "Search playlist"
        }

    val librarySongsSearchPlaceholder: String
        get() = when (languageCode) {
            "ru" -> "Поиск в песнях"
            "fr" -> "Rechercher dans les titres"
            "ko" -> "노래 검색"
            else -> "Search songs"
        }

    val noMatchingSongsTitle: String
        get() = when (languageCode) {
            "ru" -> "Ничего не найдено"
            "fr" -> "Aucun titre correspondant"
            "ko" -> "일치하는 노래 없음"
            else -> "No matching songs"
        }

    fun noMatchingSongsMessage(query: String): String = when (languageCode) {
        "ru" -> "В этом плейлисте нет треков по запросу «$query»."
        "fr" -> "Aucun titre ne correspond à « $query » dans cette playlist."
        "ko" -> "이 플레이리스트에서 \"$query\"와 일치하는 노래가 없습니다."
        else -> "No songs match \"$query\" in this playlist."
    }

    fun noMatchingLibrarySongsMessage(query: String): String = when (languageCode) {
        "ru" -> "В вашей медиатеке нет треков по запросу «$query»."
        "fr" -> "Aucun titre ne correspond à « $query » dans votre bibliothèque."
        "ko" -> "보관함에서 \"$query\"와 일치하는 노래가 없습니다."
        else -> "No songs match \"$query\" in your library."
    }

    val noPlayableTracksTitle: String
        get() = when (languageCode) {
            "ru" -> "Нет доступных треков"
            "fr" -> "Aucun titre lisible"
            "ko" -> "재생 가능한 트랙 없음"
            else -> "No playable tracks"
        }

    val noPlayableTracksMessage: String
        get() = when (languageCode) {
            "ru" -> "В этом релизе нет треков, доступных для воспроизведения в выбранном регионе."
            "fr" -> "Cette sortie ne contient aucun titre lisible dans cette région."
            "ko" -> "선택한 스토어 지역에서 재생할 수 있는 트랙이 없습니다."
            else -> "This release did not include any tracks Apple can play in this storefront."
        }

    val loadingTracksLabel: String
        get() = when (languageCode) {
            "ru" -> "Загрузка треков…"
            "fr" -> "Chargement des titres…"
            "ko" -> "트랙 불러오는 중…"
            else -> "Loading tracks…"
        }

    val loadingChartLabel: String
        get() = when (languageCode) {
            "ru" -> "Загрузка чарта…"
            "fr" -> "Chargement du classement…"
            "ko" -> "차트 불러오는 중…"
            else -> "Loading chart…"
        }

    val loadingArtistLabel: String
        get() = when (languageCode) {
            "ru" -> "Загрузка исполнителя…"
            "fr" -> "Chargement de l'artiste…"
            "ko" -> "아티스트 불러오는 중…"
            else -> "Loading artist…"
        }

    val notAvailableInRegion: String
        get() = when (languageCode) {
            "ru" -> "Недоступно в вашем регионе"
            "fr" -> "Indisponible dans votre région"
            "ko" -> "현재 지역에서 재생할 수 없음"
            else -> "Not available in your region"
        }

    val removingTrack: String
        get() = when (languageCode) {
            "ru" -> "Удаление…"
            "fr" -> "Suppression…"
            "ko" -> "제거 중…"
            else -> "Removing…"
        }

    val chartEmptyTitle: String
        get() = when (languageCode) {
            "ru" -> "Чарт пуст"
            "fr" -> "Le classement est vide"
            "ko" -> "차트가 비어 있습니다"
            else -> "Chart is empty"
        }

    val chartEmptyMessage: String
        get() = when (languageCode) {
            "ru" -> "Apple Music не вернул треки для этого чарта в выбранном регионе."
            "fr" -> "Apple Music n'a renvoyé aucun élément pour ce classement dans cette région."
            "ko" -> "선택한 지역에서 이 차트에 대한 항목이 반환되지 않았습니다."
            else -> "Apple Music returned no items for this chart in the selected storefront."
        }

    val playTopSongs: String
        get() = when (languageCode) {
            "ru" -> "Слушать топ треков"
            "fr" -> "Lire les meilleurs titres"
            "ko" -> "인기 곡 재생"
            else -> "Play top songs"
        }

    val artistEmptyTitle: String
        get() = when (languageCode) {
            "ru" -> "Пока ничего нет"
            "fr" -> "Rien ici pour le moment"
            "ko" -> "표시할 항목 없음"
            else -> "Nothing here yet"
        }

    val artistEmptyMessage: String
        get() = when (languageCode) {
            "ru" -> "Apple Music не вернул треки или альбомы для этого исполнителя."
            "fr" -> "Apple Music n'a renvoyé ni titres ni albums pour cet artiste."
            "ko" -> "Apple Music에서 이 아티스트의 노래나 앨범을 반환하지 않았습니다."
            else -> "Apple Music did not return songs or albums for this artist."
        }

    fun removePlaylistConfirmTitle(title: String): String = when (languageCode) {
        "ru" -> "Удалить «$title»?"
        "fr" -> "Supprimer « $title » ?"
        "ko" -> "\"$title\" 플레이리스트를 삭제할까요?"
        else -> "Remove \"$title\"?"
    }

    val removePlaylistConfirmMessage: String
        get() = when (languageCode) {
            "ru" -> "Удалить плейлист из медиатеки Apple Music или только скрыть его в Sonora?"
            "fr" -> "Supprimer cette playlist de la bibliothèque Apple Music ou la masquer uniquement dans Sonora ?"
            "ko" -> "Apple Music 보관함에서 삭제할까요, 아니면 Sonora에서만 숨길까요?"
            else -> "Delete this playlist from Apple Music or just hide it in Sonora?"
        }

    fun removePlaylistDownloadsConfirmText(title: String): String = when (languageCode) {
        "ru" -> "Удалить все скачанные треки плейлиста «$title» с устройства?"
        "fr" -> "Supprimer de cet appareil tous les titres téléchargés de « $title » ?"
        "ko" -> "이 기기에서 \"$title\" 플레이리스트의 다운로드한 곡을 모두 삭제할까요?"
        else -> "Remove all downloaded songs from \"$title\" from this device?"
    }

    val hideLocally: String
        get() = when (languageCode) {
            "ru" -> "Скрыть в Sonora"
            "fr" -> "Masquer dans Sonora"
            "ko" -> "Sonora에서 숨기기"
            else -> "Hide in Sonora"
        }

    val saveLocally: String
        get() = when (languageCode) {
            "ru" -> "Сохранить только в Sonora"
            "fr" -> "Enregistrer dans Sonora uniquement"
            "ko" -> "Sonora에만 저장"
            else -> "Save only in Sonora"
        }

    val playlistSearchIncomplete: String
        get() = when (languageCode) {
            "ru" -> "Не удалось проверить все плейлисты. Повторите попытку."
            "fr" -> "Certaines playlists n’ont pas pu être vérifiées. Réessayez."
            "ko" -> "일부 플레이리스트를 확인하지 못했습니다. 다시 시도해 주세요."
            else -> "Couldn’t check all playlists. Please try again."
        }

    val songNotInPlaylists: String
        get() = when (languageCode) {
            "ru" -> "Трек не найден в ваших плейлистах."
            "fr" -> "Titre introuvable dans vos playlists."
            "ko" -> "플레이리스트에 이 곡이 없습니다."
            else -> "Song was not found in your library playlists."
        }

    val customCoversStoredLocallyHint: String
        get() = when (languageCode) {
            "ru" -> "Пользовательские обложки хранятся локально на этом устройстве."
            "fr" -> "Les pochettes personnalisées sont enregistrées localement sur cet appareil."
            "ko" -> "사용자 지정 커버는 이 기기에 로컬로 저장됩니다."
            else -> "Custom covers are stored locally on this device."
        }

    fun addedToPlaylistNotice(playlistTitle: String): String = when (languageCode) {
        "ru" -> "Добавлено в «$playlistTitle»"
        "fr" -> "Ajouté à « $playlistTitle »"
        "ko" -> "\"$playlistTitle\"에 추가됨"
        else -> "Added to \"$playlistTitle\""
    }

    fun createdPlaylistWithTrackNotice(playlistTitle: String, trackTitle: String): String = when (languageCode) {
        "ru" -> "Создан плейлист «$playlistTitle» с треком «$trackTitle»"
        "fr" -> "Playlist « $playlistTitle » créée avec « $trackTitle »"
        "ko" -> "\"$trackTitle\"이(가) 포함된 \"$playlistTitle\" 생성됨"
        else -> "Created \"$playlistTitle\" with \"$trackTitle\""
    }

    fun iconSwitchedNotice(label: String): String = when (languageCode) {
        "ru" -> "Иконка изменена на «$label» — лаунчеру может потребоваться несколько секунд для обновления."
        "fr" -> "Icône changée en « $label » — le lanceur peut mettre un instant à se mettre à jour."
        "ko" -> "앱 아이콘이 \"$label\"(으)로 변경되었습니다. 런처에 반영되기까지 잠시 걸릴 수 있습니다."
        else -> "App icon switched to $label — your launcher may take a moment to refresh."
    }

    val audioOnlyLabel: String
        get() = when (languageCode) {
            "ru" -> "Только аудио"
            "fr" -> "Audio uniquement"
            "ko" -> "오디오만"
            else -> "Audio only"
        }

    val downloadToStoreLocallyHint: String
        get() = when (languageCode) {
            "ru" -> "Скачайте этот трек, чтобы сохранить аудио, текст и сведения о нём на устройстве."
            "fr" -> "Téléchargez ce titre pour enregistrer l'audio, les paroles et les crédits sur votre appareil."
            "ko" -> "이 노래를 다운로드하면 오디오, 가사 및 크레딧이 기기에 저장됩니다."
            else -> "Download this song to store the audio, lyrics, and credits locally on your smartphone."
        }

    val streamProfileLabel: String
        get() = when (languageCode) {
            "ru" -> "Профиль потока"
            "fr" -> "Profil du flux"
            "ko" -> "스트림 프로필"
            else -> "Stream profile"
        }

    val audioCharacteristicsUnavailableOffline: String
        get() = when (languageCode) {
            "ru" -> "Точные характеристики аудио не были записаны для этой загрузки."
            "fr" -> "Les caractéristiques audio exactes n'ont pas été enregistrées pour ce téléchargement."
            "ko" -> "이 다운로드의 정확한 오디오 정보가 기록되지 않았습니다."
            else -> "Exact audio characteristics were not recorded for this download."
        }

    val audioCharacteristicsPlayOrDownloadHint: String
        get() = when (languageCode) {
            "ru" -> "Воспроизведите или скачайте этот трек, чтобы увидеть кодек, битрейт и частоту."
            "fr" -> "Lisez ou téléchargez ce titre pour afficher son codec, débit et échantillonnage."
            "ko" -> "코덱, 비트레이트, 샘플레이트를 확인하려면 이 노래를 재생하거나 다운로드하세요."
            else -> "Download or play this song to inspect its active codec, bitrate, and sample rate."
        }

    val availableOnAppleMusic: String
        get() = when (languageCode) {
            "ru" -> "Доступно в Apple Music"
            "fr" -> "Disponible sur Apple Music"
            "ko" -> "Apple Music에서 제공"
            else -> "Available on Apple Music"
        }

    val creditsAndReleaseInfo: String
        get() = when (languageCode) {
            "ru" -> "Авторы и сведения о релизе"
            "fr" -> "Crédits et infos de sortie"
            "ko" -> "크레딧 및 발매 정보"
            else -> "Credits & Release Info"
        }

    val albumLabel: String
        get() = when (languageCode) {
            "ru" -> "Альбом"
            "fr" -> "Album"
            "ko" -> "앨범"
            else -> "Album"
        }

    val composerLabel: String
        get() = when (languageCode) {
            "ru" -> "Композитор"
            "fr" -> "Compositeur"
            "ko" -> "작곡가"
            else -> "Composer"
        }

    val releaseDateLabel: String
        get() = when (languageCode) {
            "ru" -> "Дата выхода"
            "fr" -> "Date de sortie"
            "ko" -> "발매일"
            else -> "Release date"
        }

    val genreLabel: String
        get() = when (languageCode) {
            "ru" -> "Жанр"
            "fr" -> "Genre"
            "ko" -> "장르"
            else -> "Genre"
        }

    val recordLabelTitle: String
        get() = when (languageCode) {
            "ru" -> "Лейбл"
            "fr" -> "Label"
            "ko" -> "레이블"
            else -> "Record label"
        }

    val trackNumberLabel: String
        get() = when (languageCode) {
            "ru" -> "Трек"
            "fr" -> "Piste"
            "ko" -> "트랙"
            else -> "Track"
        }

    val attributionLabel: String
        get() = when (languageCode) {
            "ru" -> "Атрибуция"
            "fr" -> "Attribution"
            "ko" -> "저작자 표시"
            else -> "Attribution"
        }

    val copyrightLabel: String
        get() = when (languageCode) {
            "ru" -> "Авторские права"
            "fr" -> "Droits d'auteur"
            "ko" -> "저작권"
            else -> "Copyright"
        }

    val creditsOfflineAutoHint: String
        get() = when (languageCode) {
            "ru" -> "Офлайн — полные сведения из Apple Music загрузятся автоматически при подключении к сети и сохранятся в кэше."
            "fr" -> "Hors ligne — les crédits complets d'Apple Music se chargeront automatiquement une fois en ligne et seront mis en cache."
            "ko" -> "오프라인 — 온라인에 연결되면 Apple Music 크레딧이 자동으로 로드되어 오프라인용으로 캐시됩니다."
            else -> "Offline — full Apple Music credits will load automatically when online and be cached for offline viewing."
        }

    fun downloadingTitleNotification(title: String): String = when (languageCode) {
        "ru" -> "Загрузка: $title"
        "fr" -> "Téléchargement : $title"
        "ko" -> "다운로드 중: $title"
        else -> "Downloading: $title"
    }

    val preparingDownloadsNotification: String
        get() = when (languageCode) {
            "ru" -> "Подготовка загрузок…"
            "fr" -> "Préparation des téléchargements…"
            "ko" -> "다운로드 준비 중…"
            else -> "Preparing downloads…"
        }

    fun moreInQueueNotification(remaining: Int): String = when (languageCode) {
        "ru" -> "ещё $remaining в очереди"
        "fr" -> "$remaining de plus en file"
        "ko" -> "대기열에 ${remaining}곡 남음"
        else -> "$remaining more in queue"
    }

    fun songsQueuedNotification(count: Int): String = when (languageCode) {
        "ru" -> "В очереди: $count"
        "fr" -> "$count titre${if (count == 1) "" else "s"} en attente"
        "ko" -> "${count}곡 대기 중"
        else -> "$count song${if (count == 1) "" else "s"} queued"
    }

    val finishingUpNotification: String
        get() = when (languageCode) {
            "ru" -> "Завершение…"
            "fr" -> "Finalisation…"
            "ko" -> "마무리 중…"
            else -> "Finishing up…"
        }

    fun removeCollectionDownloadsConfirmText(count: Int, title: String): String = when (languageCode) {
        "ru" -> "Удалить все загруженные треки ($count) и их офлайн-тексты из «$title»?"
        "fr" -> "Supprimer tous les titres téléchargés ($count) et leurs paroles hors ligne de « $title » ?"
        "ko" -> "\"$title\"에서 다운로드한 노래 ${count}곡과 오프라인 가사를 모두 삭제할까요?"
        else -> "Remove all $count downloaded song${if (count == 1) "" else "s"} (and their offline lyrics) from \"$title\"?"
    }

    val removeLibrarySongDownloadsTitle: String
        get() = when (languageCode) {
            "ru" -> "Удалить все загрузки треков?"
            "fr" -> "Supprimer tous les titres téléchargés ?"
            "ko" -> "모든 노래 다운로드를 삭제할까요?"
            else -> "Remove all song downloads?"
        }

    fun removeLibrarySongDownloadsConfirmText(count: Int): String = when (languageCode) {
        "ru" -> "Удалить все загруженные треки ($count) и их офлайн-тексты из вашей медиатеки?"
        "fr" -> "Supprimer tous les titres téléchargés ($count) et leurs paroles hors ligne de votre bibliothèque ?"
        "ko" -> "보관함 노래에서 다운로드한 ${count}곡과 오프라인 가사를 모두 삭제할까요?"
        else -> "Remove all $count downloaded song${if (count == 1) "" else "s"} (and their offline lyrics) from your Library songs?"
    }

    fun downloadingProgressText(done: Int, total: Int): String = when (languageCode) {
        "ru" -> "Загрузка $done/$total"
        "fr" -> "Téléchargement $done/$total"
        "ko" -> "다운로드 중 $done/$total"
        else -> "Downloading $done/$total"
    }

    val customCoverUpdatedNotice: String
        get() = when (languageCode) {
            "ru" -> "Обложка обновлена"
            "fr" -> "Pochette personnalisée mise à jour"
            "ko" -> "사용자 지정 커버가 업데이트되었습니다"
            else -> "Custom cover updated"
        }

    fun createdPlaylistNotice(title: String): String = when (languageCode) {
        "ru" -> "Создан плейлист «$title»"
        "fr" -> "Playlist « $title » créée"
        "ko" -> "\"$title\" 플레이리스트가 생성되었습니다"
        else -> "Created playlist \"$title\""
    }

    fun preparingPlaylistDownloadNotice(title: String): String = when (languageCode) {
        "ru" -> "Подготовка «$title» к загрузке…"
        "fr" -> "Préparation du téléchargement de « $title »…"
        "ko" -> "\"$title\" 다운로드 준비 중…"
        else -> "Preparing \"$title\" for download…"
    }

    fun queuedSongsNotice(count: Int): String = when (languageCode) {
        "ru" -> "В очередь на загрузку добавлено: $count (с текстами)"
        "fr" -> "$count titre${if (count == 1) "" else "s"} mis en file de téléchargement (avec paroles)"
        "ko" -> "${count}곡(가사 포함)이 다운로드 대기열에 추가되었습니다"
        else -> "Queued $count song${if (count == 1) "" else "s"} (with lyrics) for download"
    }

    val allSongsAlreadyDownloadedNotice: String
        get() = when (languageCode) {
            "ru" -> "Все треки уже загружены или загружаются"
            "fr" -> "Tous les titres sont déjà téléchargés ou en cours"
            "ko" -> "모든 노래가 이미 다운로드되었거나 진행 중입니다"
            else -> "All songs are already downloaded or in progress"
        }

    fun queuedPlaylistSongsNotice(count: Int, title: String): String = when (languageCode) {
        "ru" -> "В очередь добавлено $count из «$title»"
        "fr" -> "$count titre${if (count == 1) "" else "s"} en attente depuis « $title »"
        "ko" -> "\"$title\"에서 ${count}곡이 대기열에 추가되었습니다"
        else -> "Queued $count song${if (count == 1) "" else "s"} from \"$title\""
    }

    fun noTracksInPlaylistNotice(title: String): String = when (languageCode) {
        "ru" -> "В «$title» нет треков"
        "fr" -> "Aucun titre dans « $title »"
        "ko" -> "\"$title\"에 트랙이 없습니다"
        else -> "No tracks in \"$title\""
    }

    fun allPlaylistSongsAlreadyDownloadedNotice(title: String): String = when (languageCode) {
        "ru" -> "Все треки из «$title» уже загружены"
        "fr" -> "Tous les titres de « $title » sont déjà téléchargés"
        "ko" -> "\"$title\"의 모든 노래가 이미 다운로드되었습니다"
        else -> "All songs in \"$title\" are already downloaded"
    }

    fun removedDownloadsNotice(count: Int, title: String): String = when (languageCode) {
        "ru" -> "Удалено загрузок из «$title»: $count"
        "fr" -> "$count téléchargement${if (count == 1) "" else "s"} supprimé${if (count == 1) "" else "s"} de « $title »"
        "ko" -> "\"$title\"에서 다운로드 ${count}개가 삭제되었습니다"
        else -> "Removed $count download${if (count == 1) "" else "s"} from \"$title\""
    }

    fun noDownloadedSongsInPlaylistNotice(title: String): String = when (languageCode) {
        "ru" -> "В «$title» нет загруженных треков"
        "fr" -> "Aucun titre téléchargé dans « $title »"
        "ko" -> "\"$title\"에 다운로드된 노래가 없습니다"
        else -> "No downloaded songs in \"$title\""
    }

    fun removedSongDownloadNotice(title: String): String = when (languageCode) {
        "ru" -> "Удалена загрузка: «$title»"
        "fr" -> "Téléchargement supprimé : « $title »"
        "ko" -> "\"$title\" 다운로드가 삭제되었습니다"
        else -> "Removed download for \"$title\""
    }

    fun retryingDownloadToast(reason: String): String = when (languageCode) {
        "ru" -> if (reason.isNotBlank()) "Ошибка загрузки: $reason · Повтор…" else "Повторная попытка загрузки…"
        "fr" -> if (reason.isNotBlank()) "Échec : $reason · Nouvelle tentative…" else "Nouvelle tentative de téléchargement…"
        "ko" -> if (reason.isNotBlank()) "다운로드 실패: $reason · 다시 시도 중…" else "다운로드 다시 시도 중…"
        else -> if (reason.isNotBlank()) "Download failed: $reason · Retrying…" else "Retrying download…"
    }

    val downloadingFullTrackToast: String
        get() = when (languageCode) {
            "ru" -> "Загрузка полного трека…"
            "fr" -> "Téléchargement du titre complet…"
            "ko" -> "전체 트랙 다운로드 중…"
            else -> "Downloading full track…"
        }

    fun pinToTopLabel(pinned: Boolean): String = when (languageCode) {
        "ru" -> if (pinned) "Открепить" else "Закрепить"
        "fr" -> if (pinned) "Désépingler" else "Épingler en haut"
        "ko" -> if (pinned) "상단 고정 해제" else "상단에 고정"
        else -> if (pinned) "Unpin from top" else "Pin to top"
    }

    fun recentlyAddedLayoutToggleLabel(currentlyGrid: Boolean): String = when (languageCode) {
        "ru" -> if (currentlyGrid) "Показать «Недавно добавленные» списком" else "Показать «Недавно добавленные» сеткой"
        "fr" -> if (currentlyGrid) "Afficher Ajoutés récemment en liste" else "Afficher Ajoutés récemment en grille"
        "ko" -> if (currentlyGrid) "최근 추가된 항목을 목록으로 보기" else "최근 추가된 항목을 그리드로 보기"
        else -> if (currentlyGrid) "Show Recently Added as list" else "Show Recently Added as grid"
    }

    fun lyricsSourceNote(source: String, isOffline: Boolean, isSynced: Boolean): String = buildString {
        when (languageCode) {
            "ru" -> append("Текст: $source")
            "fr" -> append("Paroles via $source")
            "ko" -> append("가사 제공: $source")
            else -> append("Lyrics via $source")
        }
        if (isOffline) append(" · $lyricsSavedOffline")
        if (isSynced) append(" · $lyricsTapToSeek")
    }

    fun upToDateText(version: String): String = when (languageCode) {
        "ru" -> "$upToDate (v$version)"
        "fr" -> "$upToDate (v$version)"
        "ko" -> "$upToDate (v$version)"
        else -> "$upToDate (v$version)"
    }

    val settingsCategoryBackup: String
        get() = when (languageCode) {
            "ru" -> "Резервная копия"
            "fr" -> "Sauvegarde et restauration"
            "ko" -> "백업 및 복원"
            else -> "Backup & Restore"
        }

    val backupHubSubtitle: String
        get() = when (languageCode) {
            "ru" -> "Экспорт и импорт настроек, профиля, плейлистов и треков"
            "fr" -> "Exporter et importer réglages, profil, playlists et titres"
            "ko" -> "설정, 프로필, 플레이리스트 및 다운로드 내보내기/가져오기"
            else -> "Export & import settings, profile, playlists & downloads"
        }

    val backupExportSectionTitle: String
        get() = when (languageCode) {
            "ru" -> "Экспорт резервной копии"
            "fr" -> "Exporter une sauvegarde"
            "ko" -> "백업 내보내기"
            else -> "Export backup"
        }

    val backupExportSectionSubtitle: String
        get() = when (languageCode) {
            "ru" -> "Сохраните переносимый архив .zip, чтобы перенести Sonora на другое устройство или переустановить без потери данных."
            "fr" -> "Enregistrez une archive .zip portable pour transférer Sonora vers un autre appareil ou réinstaller sans perte."
            "ko" -> "다른 기기로 옮기거나 안전하게 재설치할 수 있도록 휴대용 .zip 백업 파일을 저장합니다."
            else -> "Save a portable .zip archive to move Sonora to another device or reinstall safely."
        }

    val backupOptionSettingsTitle: String
        get() = when (languageCode) {
            "ru" -> "Настройки приложения"
            "fr" -> "Réglages de l’application"
            "ko" -> "앱 설정 및 환경설정"
            else -> "App settings & preferences"
        }

    val backupOptionSettingsSubtitle: String
        get() = when (languageCode) {
            "ru" -> "Тема, цвета, язык, качество аудио, улучшение звука, сортировки, закреплённые плейлисты и недавние запросы"
            "fr" -> "Thème, couleurs, langue, qualité audio, amélioration du son, tris, playlists épinglées et recherches récentes"
            "ko" -> "테마, 색상, 언어, 오디오 품질, 사운드 향상, 정렬 기준, 고정된 플레이리스트 및 최근 검색"
            else -> "Theme, colors, language, audio quality, sound enhancer, sort orders, pinned playlists & recent searches"
        }

    val backupOptionPlaylistsTitle: String
        get() = when (languageCode) {
            "ru" -> "Плейлисты, обложки и кэш списков"
            "fr" -> "Playlists, pochettes et listes en cache"
            "ko" -> "플레이리스트, 커버 및 캐시된 목록"
            else -> "Playlists, covers & cached lists"
        }

    val backupOptionPlaylistsSubtitle: String
        get() = when (languageCode) {
            "ru" -> "Собственные обложки, локальные правки, скрытые плейлисты и кэшированные списки медиатеки и плейлистов"
            "fr" -> "Pochettes personnalisées, modifications locales, playlists masquées et instantanés en cache"
            "ko" -> "사용자 지정 커버, 로컬 편집, 숨겨진 플레이리스트 및 캐시된 보관함/플레이리스트 목록"
            else -> "Custom playlist covers, local edits, hidden playlists & cached library/playlist snapshots"
        }

    val backupOptionSessionTitle: String
        get() = when (languageCode) {
            "ru" -> "Профиль Apple Music (веб-сессия)"
            "fr" -> "Profil web Apple Music"
            "ko" -> "Apple Music 웹 프로필"
            else -> "Apple Music web profile"
        }

    fun backupOptionSessionSubtitleSignedIn(storefront: String): String = when (languageCode) {
        "ru" -> "Включить активную веб-сессию (${storefront.uppercase()})"
        "fr" -> "Inclure la session web connectée (${storefront.uppercase()})"
        "ko" -> "로그인된 웹 세션 포함 (${storefront.uppercase()})"
        else -> "Include signed-in web session (${storefront.uppercase()})"
    }

    val backupOptionSessionSubtitleSignedOut: String
        get() = when (languageCode) {
            "ru" -> "Сначала войдите в Apple Music, чтобы добавить профиль в копию"
            "fr" -> "Connectez-vous d’abord à Apple Music pour inclure votre profil"
            "ko" -> "프로필을 포함하려면 먼저 Apple Music에 로그인하세요"
            else -> "Sign in to Apple Music first to include your profile"
        }

    val backupSessionPrivacyWarning: String
        get() = when (languageCode) {
            "ru" -> "Архив содержит незашифрованный токен веб-сессии Apple Music. Не передавайте архив другим людям. Вход Native FairPlay привязан к устройству и после переноса потребует повторного входа."
            "fr" -> "Cette archive contient votre session web Apple Music en clair. Ne la partagez pas. La connexion Native FairPlay est liée à l’appareil et devra être refaite."
            "ko" -> "내보낸 파일에는 암호화되지 않은 Apple Music 웹 세션 토큰이 포함됩니다. 공유하지 마세요. Native FairPlay 로그인은 기기에 종속되어 새 설치에서 다시 로그인해야 합니다."
            else -> "This archive contains your unencrypted Apple Music web session. Do not share it. Native FairPlay sign-in is device-bound and must be signed in again after moving."
        }

    val backupOptionOfflineTitle: String
        get() = when (languageCode) {
            "ru" -> "Загруженные треки и ссылки"
            "fr" -> "Titres téléchargés et liens"
            "ko" -> "다운로드한 노래 및 링크"
            else -> "Downloaded songs & links"
        }

    fun backupOptionOfflineSubtitle(totalCount: Int): String = when (languageCode) {
        "ru" -> if (totalCount == 0) {
            "На этом устройстве пока нет загруженных треков"
        } else {
            "Ссылки, метаданные, тексты и сведения для ${trackCountText(totalCount)}"
        }
        "fr" -> if (totalCount == 0) {
            "Aucun titre téléchargé sur cet appareil pour l’instant"
        } else {
            "Liens, métadonnées, paroles et crédits pour ${trackCountText(totalCount)}"
        }
        "ko" -> if (totalCount == 0) {
            "이 기기에 다운로드된 노래가 아직 없습니다"
        } else {
            "${trackCountText(totalCount)}의 링크, 메타데이터, 가사 및 크레딧 내보내기"
        }
        else -> if (totalCount == 0) {
            "No downloaded songs on this device yet"
        } else {
            "Export links, metadata, lyrics & credits for ${trackCountText(totalCount)}"
        }
    }

    val backupOptionOfflineAudioTitle: String
        get() = when (languageCode) {
            "ru" -> "Включить офлайн-аудиофайлы"
            "fr" -> "Inclure les fichiers audio hors ligne"
            "ko" -> "오프라인 오디오 파일 포함"
            else -> "Include offline audio files"
        }

    fun backupOptionOfflineAudioSubtitle(
        portableCount: Int,
        portableSize: String,
        deviceBoundCount: Int,
    ): String = when (languageCode) {
        "ru" -> buildString {
            if (portableCount > 0) {
                append("${trackCountText(portableCount)} · $portableSize — готовы к воспроизведению сразу после импорта")
            } else {
                append("Нет переносимых аудиофайлов — будут экспортированы только ссылки")
            }
            if (deviceBoundCount > 0) {
                append(". Ещё $deviceBoundCount с DRM-лицензией сохранятся как ссылки для докачки в 1 нажатие")
            }
        }
        "fr" -> buildString {
            if (portableCount > 0) {
                append("${trackCountText(portableCount)} · $portableSize — lisibles immédiatement après import")
            } else {
                append("Aucun fichier audio portable — seuls les liens seront exportés")
            }
            if (deviceBoundCount > 0) {
                append(". $deviceBoundCount autre(s) protégé(s) par DRM seront exportés comme liens à retélécharger en 1 clic")
            }
        }
        "ko" -> buildString {
            if (portableCount > 0) {
                append("${trackCountText(portableCount)} · $portableSize — 가져온 직후 바로 재생 가능")
            } else {
                append("이동 가능한 오디오 파일 없음 — 링크만 내보냅니다")
            }
            if (deviceBoundCount > 0) {
                append(". DRM 보호된 ${deviceBoundCount}곡은 한 번의 탭으로 다시 다운로드할 수 있게 링크로 저장됩니다")
            }
        }
        else -> buildString {
            if (portableCount > 0) {
                append("${trackCountText(portableCount)} · $portableSize — playable immediately after import")
            } else {
                append("No portable audio files found — track links will still be exported")
            }
            if (deviceBoundCount > 0) {
                append(". $deviceBoundCount DRM-bound track${if (deviceBoundCount == 1) "" else "s"} will export as links for 1-tap re-download")
            }
        }
    }

    val backupExportButton: String
        get() = when (languageCode) {
            "ru" -> "Экспортировать (.zip)"
            "fr" -> "Exporter la sauvegarde (.zip)"
            "ko" -> "백업 내보내기 (.zip)"
            else -> "Export backup (.zip)"
        }

    val backupExporting: String
        get() = when (languageCode) {
            "ru" -> "Создание резервной копии…"
            "fr" -> "Exportation de la sauvegarde…"
            "ko" -> "백업 내보내는 중…"
            else -> "Exporting backup…"
        }

    fun backupExportSuccess(sizeLabel: String, trackCount: Int, audioCount: Int): String = when (languageCode) {
        "ru" -> buildString {
            append("Резервная копия сохранена ($sizeLabel)")
            if (trackCount > 0) {
                append(" · треков: $trackCount")
                if (audioCount > 0) append(" (с аудио: $audioCount)")
            }
        }
        "fr" -> buildString {
            append("Sauvegarde enregistrée ($sizeLabel)")
            if (trackCount > 0) {
                append(" · $trackCount titre${if (trackCount == 1) "" else "s"}")
                if (audioCount > 0) append(" ($audioCount avec audio)")
            }
        }
        "ko" -> buildString {
            append("백업이 저장되었습니다 ($sizeLabel)")
            if (trackCount > 0) {
                append(" · ${trackCount}곡")
                if (audioCount > 0) append(" (오디오 포함 ${audioCount}곡)")
            }
        }
        else -> buildString {
            append("Backup saved ($sizeLabel)")
            if (trackCount > 0) {
                append(" · $trackCount track${if (trackCount == 1) "" else "s"}")
                if (audioCount > 0) append(" ($audioCount with audio)")
            }
        }
    }

    val backupImportSectionTitle: String
        get() = when (languageCode) {
            "ru" -> "Восстановление из копии"
            "fr" -> "Restaurer depuis une sauvegarde"
            "ko" -> "백업에서 복원"
            else -> "Restore from backup"
        }

    val backupImportSectionSubtitle: String
        get() = when (languageCode) {
            "ru" -> "Выберите архив Sonora (.zip), чтобы сначала посмотреть его содержимое, а затем восстановить."
            "fr" -> "Sélectionnez une archive Sonora (.zip) pour vérifier son contenu avant de restaurer."
            "ko" -> "Sonora .zip 백업 파일을 선택해 내용을 먼저 확인한 뒤 복원할 수 있습니다."
            else -> "Pick a Sonora .zip backup to preview its contents before restoring."
        }

    val backupImportButton: String
        get() = when (languageCode) {
            "ru" -> "Выбрать файл копии"
            "fr" -> "Choisir un fichier de sauvegarde"
            "ko" -> "백업 파일 선택"
            else -> "Choose backup file"
        }

    val backupInspecting: String
        get() = when (languageCode) {
            "ru" -> "Чтение архива…"
            "fr" -> "Lecture de l’archive…"
            "ko" -> "백업 파일 읽는 중…"
            else -> "Reading backup archive…"
        }

    val backupImporting: String
        get() = when (languageCode) {
            "ru" -> "Восстановление данных…"
            "fr" -> "Restauration en cours…"
            "ko" -> "백업 복원 중…"
            else -> "Restoring backup…"
        }

    val backupConfirmTitle: String
        get() = when (languageCode) {
            "ru" -> "Восстановить эту копию?"
            "fr" -> "Restaurer cette sauvegarde ?"
            "ko" -> "이 백업을 복원할까요?"
            else -> "Restore this backup?"
        }

    val backupConfirmButton: String
        get() = when (languageCode) {
            "ru" -> "Восстановить"
            "fr" -> "Restaurer"
            "ko" -> "복원"
            else -> "Restore"
        }

    fun backupManifestCreated(appVersion: String, dateText: String): String = when (languageCode) {
        "ru" -> "Создано в Sonora v$appVersion · $dateText"
        "fr" -> "Créée avec Sonora v$appVersion · $dateText"
        "ko" -> "Sonora v${appVersion}에서 생성됨 · $dateText"
        else -> "Created with Sonora v$appVersion · $dateText"
    }

    fun backupManifestSessionLine(storefront: String?): String = when (languageCode) {
        "ru" -> if (!storefront.isNullOrBlank()) "Веб-профиль Apple Music (${storefront.uppercase()})" else "Веб-профиль Apple Music"
        "fr" -> if (!storefront.isNullOrBlank()) "Profil web Apple Music (${storefront.uppercase()})" else "Profil web Apple Music"
        "ko" -> if (!storefront.isNullOrBlank()) "Apple Music 웹 프로필 (${storefront.uppercase()})" else "Apple Music 웹 프로필"
        else -> if (!storefront.isNullOrBlank()) "Apple Music web profile (${storefront.uppercase()})" else "Apple Music web profile"
    }

    fun backupManifestPlaylistsLine(overrides: Int, covers: Int, caches: Int): String = when (languageCode) {
        "ru" -> "Плейлисты и кэш (обложек: $covers, кэш-снимков: $caches${if (overrides > 0) ", правок: $overrides" else ""})"
        "fr" -> "Playlists et cache ($covers pochette${if (covers == 1) "" else "s"}, $caches cache${if (caches == 1) "" else "s"}${if (overrides > 0) ", $overrides modif." else ""})"
        "ko" -> "플레이리스트 및 캐시 (커버 ${covers}개, 캐시 ${caches}개${if (overrides > 0) ", 편집 ${overrides}개" else ""})"
        else -> "Playlists & cache ($covers cover${if (covers == 1) "" else "s"}, $caches cached snapshot${if (caches == 1) "" else "s"}${if (overrides > 0) ", $overrides custom edit${if (overrides == 1) "" else "s"}" else ""})"
    }

    fun backupManifestOfflineLine(total: Int, portableAudio: Int, portableSize: String): String = when (languageCode) {
        "ru" -> if (portableAudio > 0) {
            "Офлайн-треки: ${trackCountText(total)} ($portableAudio с аудио · $portableSize)"
        } else {
            "Ссылки на загруженные треки: ${trackCountText(total)}"
        }
        "fr" -> if (portableAudio > 0) {
            "Titres hors ligne : ${trackCountText(total)} ($portableAudio avec audio · $portableSize)"
        } else {
            "Liens de titres téléchargés : ${trackCountText(total)}"
        }
        "ko" -> if (portableAudio > 0) {
            "오프라인 노래: ${trackCountText(total)} (오디오 포함 ${portableAudio}곡 · $portableSize)"
        } else {
            "다운로드한 노래 링크: ${trackCountText(total)}"
        }
        else -> if (portableAudio > 0) {
            "Offline songs: ${trackCountText(total)} ($portableAudio with audio · $portableSize)"
        } else {
            "Downloaded song links: ${trackCountText(total)}"
        }
    }

    val backupConfirmMergeNote: String
        get() = when (languageCode) {
            "ru" -> "Уже загруженные на этом устройстве треки сохранятся. Настройки и веб-сессия (если есть в архиве) будут обновлены."
            "fr" -> "Les titres déjà téléchargés sur cet appareil seront conservés. Les réglages et la session web (si inclus) seront mis à jour."
            "ko" -> "이 기기에 이미 다운로드된 노래는 유지됩니다. 설정과 웹 세션(포함된 경우)은 백업 내용으로 업데이트됩니다."
            else -> "Existing downloaded songs on this device are kept. Settings and the signed-in web session (if included) will be updated."
        }

    val backupRestoreCompleteTitle: String
        get() = when (languageCode) {
            "ru" -> "Резервная копия восстановлена"
            "fr" -> "Sauvegarde restaurée"
            "ko" -> "백업 복원 완료"
            else -> "Backup restored"
        }

    fun backupRestoreSummary(
        settings: Boolean,
        session: Boolean,
        covers: Int,
        caches: Int,
        offlineAudio: Int,
        pendingDownloadCount: Int,
    ): String {
        val parts = mutableListOf<String>()
        when (languageCode) {
            "ru" -> {
                if (settings) parts += "настройки"
                if (session) parts += "веб-профиль Apple Music"
                if (covers > 0) parts += "обложки ($covers)"
                if (caches > 0) parts += "кэш списков ($caches)"
                if (offlineAudio > 0) parts += "офлайн-треки с аудио ($offlineAudio)"
                if (pendingDownloadCount > 0) parts += "доступно для докачки: $pendingDownloadCount"
            }
            "fr" -> {
                if (settings) parts += "réglages"
                if (session) parts += "profil web Apple Music"
                if (covers > 0) parts += "$covers pochette${if (covers == 1) "" else "s"}"
                if (caches > 0) parts += "$caches cache${if (caches == 1) "" else "s"}"
                if (offlineAudio > 0) parts += "$offlineAudio titre${if (offlineAudio == 1) "" else "s"} hors ligne"
                if (pendingDownloadCount > 0) parts += "$pendingDownloadCount à retélécharger"
            }
            "ko" -> {
                if (settings) parts += "설정"
                if (session) parts += "Apple Music 웹 프로필"
                if (covers > 0) parts += "커버 ${covers}개"
                if (caches > 0) parts += "캐시 ${caches}개"
                if (offlineAudio > 0) parts += "오프라인 오디오 ${offlineAudio}곡"
                if (pendingDownloadCount > 0) parts += "다시 다운로드 필요 ${pendingDownloadCount}곡"
            }
            else -> {
                if (settings) parts += "settings"
                if (session) parts += "Apple Music web profile"
                if (covers > 0) parts += "$covers cover${if (covers == 1) "" else "s"}"
                if (caches > 0) parts += "$caches cached list${if (caches == 1) "" else "s"}"
                if (offlineAudio > 0) parts += "$offlineAudio offline audio track${if (offlineAudio == 1) "" else "s"}"
                if (pendingDownloadCount > 0) parts += "$pendingDownloadCount ready to re-download"
            }
        }
        return if (parts.isEmpty()) {
            when (languageCode) {
                "ru" -> "Новых данных для восстановления не найдено (всё уже актуально)."
                "fr" -> "Aucune nouvelle donnée à restaurer (tout est déjà à jour)."
                "ko" -> "새로 복원할 데이터가 없습니다 (이미 최신 상태입니다)."
                else -> "No new items needed restoring (everything was already up to date)."
            }
        } else {
            parts.joinToString(" · ")
        }
    }

    fun backupRedownloadButton(count: Int): String = when (languageCode) {
        "ru" -> "Скачать заново (${trackCountText(count)})"
        "fr" -> "Retélécharger ${trackCountText(count)}"
        "ko" -> "${trackCountText(count)} 다시 다운로드"
        else -> "Re-download ${trackCountText(count)}"
    }

    val backupFailedPrefix: String
        get() = when (languageCode) {
            "ru" -> "Ошибка экспорта"
            "fr" -> "Échec de l’exportation"
            "ko" -> "내보내기 실패"
            else -> "Export failed"
        }

    val backupRestoreFailedPrefix: String
        get() = when (languageCode) {
            "ru" -> "Ошибка восстановления"
            "fr" -> "Échec de la restauration"
            "ko" -> "복원 실패"
            else -> "Restore failed"
        }

    val miniPlayerArtworkBgTitle: String
        get() = when (languageCode) {
            "ru" -> "Цвета обложки в миниплеере"
            "fr" -> "Mini-lecteur aux couleurs de la pochette"
            "ko" -> "미니 플레이어 앨범 아트 색상"
            else -> "Artwork-matched miniplayer"
        }

    val miniPlayerArtworkBgSubtitle: String
        get() = when (languageCode) {
            "ru" -> "Окрашивать миниплеер в оттенки обложки текущего трека, как в полноэкранном плеере"
            "fr" -> "Teinter le mini-lecteur aux couleurs de la pochette du titre en cours"
            "ko" -> "전체 화면 플레이어처럼 현재 곡의 커버 색상으로 미니 플레이어를 물들입니다"
            else -> "Tint the miniplayer with colors from the playing song’s artwork, like the fullscreen player"
        }

    val miniPlayerArtworkIntensityLabel: String
        get() = when (languageCode) {
            "ru" -> "Интенсивность оттенка миниплеера"
            "fr" -> "Intensité de la teinte du mini-lecteur"
            "ko" -> "미니 플레이어 색상 강도"
            else -> "Miniplayer color intensity"
        }

    val miniPlayerAnimateBgTitle: String
        get() = when (languageCode) {
            "ru" -> "Анимировать фон миниплеера"
            "fr" -> "Animer le fond du mini-lecteur"
            "ko" -> "미니 플레이어 배경 애니메이션"
            else -> "Animate miniplayer background"
        }

    val miniPlayerAnimateBgSubtitle: String
        get() = when (languageCode) {
            "ru" -> "Плавно переливать оттенки обложки внутри миниплеера"
            "fr" -> "Faire onduler doucement les nuances de la pochette dans le mini-lecteur"
            "ko" -> "앨범 커버 색상이 미니 플레이어 안에서 부드럽게 흐르도록 합니다"
            else -> "Slowly drift and blend across the song cover’s colors inside the miniplayer"
        }

    val favoriteSong: String
        get() = when (languageCode) {
            "ru" -> "В «Любимые песни»"
            "fr" -> "Ajouter aux Favoris"
            "ko" -> "즐겨찾기에 추가"
            else -> "Favorite"
        }

    val unfavoriteSong: String
        get() = when (languageCode) {
            "ru" -> "Убрать из «Любимых песен»"
            "fr" -> "Retirer des Favoris"
            "ko" -> "즐겨찾기에서 제거"
            else -> "Remove Favorite"
        }

    fun favoritedSongNotice(title: String): String = when (languageCode) {
        "ru" -> "Добавлено в «Любимые песни»: «$title»"
        "fr" -> "Ajouté aux Favoris : « $title »"
        "ko" -> "즐겨찾기에 추가됨: \"$title\""
        else -> "Added to Favorite Songs: \"$title\""
    }

    fun unfavoritedSongNotice(title: String): String = when (languageCode) {
        "ru" -> "Удалено из «Любимых песен»: «$title»"
        "fr" -> "Retiré des Favoris : « $title »"
        "ko" -> "즐겨찾기에서 제거됨: \"$title\""
        else -> "Removed from Favorite Songs: \"$title\""
    }

    val settingsGroupFloatingBars: String
        get() = when (languageCode) {
            "ru" -> "Миниплеер и нижняя панель"
            "fr" -> "Mini-lecteur et barre inférieure"
            "ko" -> "미니 플레이어 및 하단 바"
            else -> "Miniplayer & Bottom Bar"
        }

    val floatingBarColorSourceTitle: String
        get() = when (languageCode) {
            "ru" -> "Цветовой стиль панелей"
            "fr" -> "Style de couleur des barres"
            "ko" -> "하단 바 색상 스타일"
            else -> "Bar color style"
        }

    fun chromeBarTintModeLabel(mode: com.sonora.music.core.ChromeBarTintMode): String = when (mode) {
        com.sonora.music.core.ChromeBarTintMode.DEFAULT -> when (languageCode) {
            "ru" -> "Стандарт"
            "fr" -> "Surface"
            "ko" -> "기본"
            else -> "Surface"
        }
        com.sonora.music.core.ChromeBarTintMode.THEME -> when (languageCode) {
            "ru" -> "Тема"
            "fr" -> "Thème"
            "ko" -> "테마"
            else -> "Theme"
        }
        com.sonora.music.core.ChromeBarTintMode.ARTWORK -> when (languageCode) {
            "ru" -> "Обложка"
            "fr" -> "Pochette"
            "ko" -> "커버"
            else -> "Artwork"
        }
    }

    fun chromeBarTintModeHint(mode: com.sonora.music.core.ChromeBarTintMode): String = when (mode) {
        com.sonora.music.core.ChromeBarTintMode.DEFAULT -> when (languageCode) {
            "ru" -> "Нейтральная поверхность Material 3 без дополнительного оттенка."
            "fr" -> "Surface Material 3 neutre sans teinte supplémentaire."
            "ko" -> "추가 색상 없이 깔끔한 기본 Material 3 표면을 사용합니다."
            else -> "Clean neutral Material 3 surface with no extra color tint."
        }
        com.sonora.music.core.ChromeBarTintMode.THEME -> when (languageCode) {
            "ru" -> "Окрашивает миниплеер и нижнее меню в динамический цвет темы приложения."
            "fr" -> "Teinte le mini-lecteur et la barre de navigation avec les couleurs dynamiques du thème."
            "ko" -> "미니 플레이어와 하단 메뉴 바에 앱의 다이나믹 테마 색상을 적용합니다."
            else -> "Tints both the miniplayer and bottom navigation pill with your app’s dynamic theme color."
        }
        com.sonora.music.core.ChromeBarTintMode.ARTWORK -> when (languageCode) {
            "ru" -> "Окрашивает миниплеер (и при желании нижнюю панель) в оттенки обложки текущего трека."
            "fr" -> "Teinte le mini-lecteur (et en option la barre inférieure) aux couleurs de la pochette en cours."
            "ko" -> "재생 중인 곡의 앨범 커버 색상으로 미니 플레이어(및 선택 시 하단 바)를 물들입니다."
            else -> "Tints the miniplayer (and optionally the bottom menu bar) with colors from the playing song’s artwork."
        }
    }

    val bottomBarArtworkBgTitle: String
        get() = when (languageCode) {
            "ru" -> "Применить и к нижней панели"
            "fr" -> "Étendre à la barre de navigation"
            "ko" -> "하단 메뉴 바에도 적용"
            else -> "Extend to bottom menu bar"
        }

    val bottomBarArtworkBgSubtitle: String
        get() = when (languageCode) {
            "ru" -> "Окрашивать и анимировать нижнее меню в тех же оттенках обложки, что и миниплеер"
            "fr" -> "Appliquer les mêmes couleurs et animations de pochette à la barre de navigation"
            "ko" -> "하단 탐색 메뉴에도 미니 플레이어와 동일한 앨범 커버 색상 및 애니메이션을 적용합니다"
            else -> "Match the floating bottom navigation pill to the same artwork tones and animation"
        }

    val miniPlayerOutlineTitle: String
        get() = when (languageCode) {
            "ru" -> "Контур миниплеера"
            "fr" -> "Contour du mini-lecteur"
            "ko" -> "미니 플레이어 테두리"
            else -> "Miniplayer outline"
        }

    val miniPlayerOutlineSubtitle: String
        get() = when (languageCode) {
            "ru" -> "Добавить тонкую настраиваемую обводку вокруг миниплеера"
            "fr" -> "Ajouter une fine bordure réglable autour du mini-lecteur"
            "ko" -> "미니 플레이어 주위에 은은하고 조절 가능한 테두리를 추가합니다"
            else -> "Add a subtle configurable border around the floating miniplayer"
        }

    val miniPlayerOutlineIntensityLabel: String
        get() = when (languageCode) {
            "ru" -> "Выраженность контура"
            "fr" -> "Intensité du contour"
            "ko" -> "테두리 강도"
            else -> "Outline strength"
        }

    val barEffectTitle: String
        get() = when (languageCode) {
            "ru" -> "Визуальный эффект"
            "fr" -> "Effet visuel"
            "ko" -> "시각 효과"
            else -> "Visual effect"
        }

    fun chromeBarEffectLabel(effect: com.sonora.music.core.ChromeBarEffect): String = when (effect) {
        com.sonora.music.core.ChromeBarEffect.FLUID -> when (languageCode) {
            "ru" -> "Свечение"
            "fr" -> "Fluide"
            "ko" -> "글로우"
            else -> "Ambient"
        }
        com.sonora.music.core.ChromeBarEffect.GLASS -> when (languageCode) {
            "ru" -> "Стекло"
            "fr" -> "Verre"
            "ko" -> "글래스"
            else -> "Glass"
        }
        com.sonora.music.core.ChromeBarEffect.COSMOS -> when (languageCode) {
            "ru" -> "Космос"
            "fr" -> "Cosmos"
            "ko" -> "코스모스"
            else -> "Space"
        }
        com.sonora.music.core.ChromeBarEffect.DEPTH -> when (languageCode) {
            "ru" -> "Глубина"
            "fr" -> "Profondeur"
            "ko" -> "입체감"
            else -> "Depth"
        }
    }

    fun chromeBarEffectHint(effect: com.sonora.music.core.ChromeBarEffect): String = when (effect) {
        com.sonora.music.core.ChromeBarEffect.FLUID -> when (languageCode) {
            "ru" -> "Плавные переливающиеся цветовые волны из оттенков обложки."
            "fr" -> "Ondes colorées fluides issues des teintes de la pochette."
            "ko" -> "앨범 커버 색상이 부드럽게 흐르며 번집니다."
            else -> "Smooth drifting color pools drawn from the song cover."
        }
        com.sonora.music.core.ChromeBarEffect.GLASS -> when (languageCode) {
            "ru" -> "Полупрозрачный стеклянный эффект с мягким верхним бликом."
            "fr" -> "Effet verre semi-transparent avec reflet lumineux supérieur."
            "ko" -> "부드러운 상단 광택이 더해진 반투명 글래스 효과입니다."
            else -> "Semi-transparent frosted glass tint with a soft top specular sheen."
        }
        com.sonora.music.core.ChromeBarEffect.COSMOS -> when (languageCode) {
            "ru" -> "Полупрозрачная космическая туманность с мерцающими искрами в тонах обложки."
            "fr" -> "Nébuleuse cosmique semi-transparente avec poussière d’étoiles scintillante."
            "ko" -> "앨범 커버 색조의 반투명 성운과 은은하게 반짝이는 별빛 효과입니다."
            else -> "Semi-transparent cosmic nebula with drifting cover-tinted starlight shimmer."
        }
        com.sonora.music.core.ChromeBarEffect.DEPTH -> when (languageCode) {
            "ru" -> "Многослойный объём с параллакс-бликом и мягкой тенью глубины."
            "fr" -> "Profondeur multicouche avec parallaxe lumineuse et relief sculpté."
            "ko" -> "입체적인 다중 레이어 패럴랙스 광택과 깊이감 있는 음영을 더합니다."
            else -> "Layered 3D depth with counter-drifting parallax light and sculpted bevel."
        }
    }

    fun playlistsCountSummary(playlistCount: Int, totalKnownTracks: Int): String {
        val playlistsPart = when (languageCode) {
            "ru" -> {
                val mod100 = playlistCount % 100
                val mod10 = playlistCount % 10
                val word = when {
                    mod100 in 11..14 -> "плейлистов"
                    mod10 == 1 -> "плейлист"
                    mod10 in 2..4 -> "плейлиста"
                    else -> "плейлистов"
                }
                "$playlistCount $word"
            }
            "fr" -> "$playlistCount playlist${if (playlistCount == 1) "" else "s"}"
            "ko" -> "플레이리스트 ${playlistCount}개"
            else -> "$playlistCount playlist${if (playlistCount == 1) "" else "s"}"
        }
        return if (totalKnownTracks > 0) "$playlistsPart · ${trackCountText(totalKnownTracks)}" else playlistsPart
    }

    fun albumsCountSummary(albumCount: Int, totalKnownTracks: Int): String {
        val albumsPart = when (languageCode) {
            "ru" -> {
                val mod100 = albumCount % 100
                val mod10 = albumCount % 10
                val word = when {
                    mod100 in 11..14 -> "альбомов"
                    mod10 == 1 -> "альбом"
                    mod10 in 2..4 -> "альбома"
                    else -> "альбомов"
                }
                "$albumCount $word"
            }
            "fr" -> "$albumCount album${if (albumCount == 1) "" else "s"}"
            "ko" -> "앨범 ${albumCount}개"
            else -> "$albumCount album${if (albumCount == 1) "" else "s"}"
        }
        return if (totalKnownTracks > 0) "$albumsPart · ${trackCountText(totalKnownTracks)}" else albumsPart
    }

    val qualitySectionTranscoded: String
        get() = when (languageCode) {
            "ru" -> "Транскодированный вывод"
            "fr" -> "Sortie transcodée"
            "ko" -> "트랜스코딩 출력"
            else -> "Transcoded output"
        }

    val qualitySectionPlayback: String
        get() = when (languageCode) {
            "ru" -> "Поток воспроизведения"
            "fr" -> "Flux de lecture"
            "ko" -> "재생 스트림"
            else -> "Playback stream"
        }

    val qualitySectionOriginal: String
        get() = when (languageCode) {
            "ru" -> "Исходный поток / файл"
            "fr" -> "Flux / fichier d’origine"
            "ko" -> "원본 스트림 / 파일"
            else -> "Original stream / file"
        }

    val qualitySectionOutput: String
        get() = when (languageCode) {
            "ru" -> "Аудиовыход устройства"
            "fr" -> "Sortie audio de l’appareil"
            "ko" -> "기기 오디오 출력"
            else -> "Device audio output"
        }

    val qualityOutputDeviceLabel: String
        get() = when (languageCode) {
            "ru" -> "Устройство"
            "fr" -> "Appareil"
            "ko" -> "출력 기기"
            else -> "Output device"
        }

    val qualityDeviceCapsLabel: String
        get() = when (languageCode) {
            "ru" -> "Формат выхода"
            "fr" -> "Format de sortie"
            "ko" -> "지원 출력 형식"
            else -> "Route format"
        }

    val qualityOriginalFormatLabel: String
        get() = when (languageCode) {
            "ru" -> "Исходный формат"
            "fr" -> "Format d’origine"
            "ko" -> "원본 형식"
            else -> "Original format"
        }

    val outputDeviceSpeaker: String
        get() = when (languageCode) {
            "ru" -> "Динамик телефона"
            "fr" -> "Haut-parleur"
            "ko" -> "기기 스피커"
            else -> "Phone speaker"
        }

    val outputDeviceWired: String
        get() = when (languageCode) {
            "ru" -> "Проводные наушники"
            "fr" -> "Casque filaire"
            "ko" -> "유선 이어폰/헤드폰"
            else -> "Wired headphones"
        }

    val outputDeviceUsb: String
        get() = when (languageCode) {
            "ru" -> "USB-аудио"
            "fr" -> "Audio USB"
            "ko" -> "USB 오디오"
            else -> "USB Audio"
        }

    val outputDeviceBluetooth: String
        get() = when (languageCode) {
            "ru" -> "Bluetooth A2DP"
            "fr" -> "Bluetooth A2DP"
            "ko" -> "Bluetooth A2DP"
            else -> "Bluetooth A2DP"
        }

    val outputDeviceBleAudio: String
        get() = when (languageCode) {
            "ru" -> "Bluetooth LE Audio"
            "fr" -> "Bluetooth LE Audio"
            "ko" -> "Bluetooth LE Audio"
            else -> "Bluetooth LE Audio"
        }

    val miniPlayerButtonsTitle: String
        get() = when (languageCode) {
            "ru" -> "Кнопки миниплеера"
            "fr" -> "Boutons du mini-lecteur"
            "ko" -> "미니 플레이어 버튼"
            else -> "Miniplayer buttons"
        }

    val miniPlayerButtonsSubtitle: String
        get() = when (languageCode) {
            "ru" -> "Выберите до 4 кнопок и расставьте их слева направо"
            "fr" -> "Choisissez jusqu’à 4 boutons et organisez-les de gauche à droite"
            "ko" -> "최대 4개의 버튼을 선택하고 왼쪽에서 오른쪽 순서를 정하세요"
            else -> "Choose up to 4 buttons and arrange their left-to-right order"
        }

    val miniPlayerButtonsReset: String
        get() = when (languageCode) {
            "ru" -> "Сбросить"
            "fr" -> "Réinitialiser"
            "ko" -> "초기화"
            else -> "Reset"
        }

    val miniPlayerButtonsAddLabel: String
        get() = when (languageCode) {
            "ru" -> "Добавить кнопку"
            "fr" -> "Ajouter un bouton"
            "ko" -> "버튼 추가"
            else -> "Add button"
        }

    fun miniPlayerButtonLabel(button: com.sonora.music.core.MiniPlayerButton): String = when (button) {
        com.sonora.music.core.MiniPlayerButton.PREVIOUS -> previous
        com.sonora.music.core.MiniPlayerButton.PLAY_PAUSE -> when (languageCode) {
            "ru" -> "Пуск / Пауза"
            "fr" -> "Lecture / Pause"
            "ko" -> "재생 / 일시정지"
            else -> "Play / Pause"
        }
        com.sonora.music.core.MiniPlayerButton.NEXT -> next
        com.sonora.music.core.MiniPlayerButton.FAVORITE -> when (languageCode) {
            "ru" -> "Любимое"
            "fr" -> "Favori"
            "ko" -> "즐겨찾기"
            else -> "Favorite"
        }
        com.sonora.music.core.MiniPlayerButton.SHUFFLE -> shuffle
        com.sonora.music.core.MiniPlayerButton.REPEAT -> when (languageCode) {
            "ru" -> "Повтор"
            "fr" -> "Répéter"
            "ko" -> "반복"
            else -> "Repeat"
        }
    }

    val moveLeftLabel: String
        get() = when (languageCode) {
            "ru" -> "Сдвинуть влево"
            "fr" -> "Déplacer à gauche"
            "ko" -> "왼쪽으로 이동"
            else -> "Move left"
        }

    val moveRightLabel: String
        get() = when (languageCode) {
            "ru" -> "Сдвинуть вправо"
            "fr" -> "Déplacer à droite"
            "ko" -> "오른쪽으로 이동"
            else -> "Move right"
        }

    val bottomBarOutlineTitle: String
        get() = when (languageCode) {
            "ru" -> "Контур нижней панели"
            "fr" -> "Contour de la barre inférieure"
            "ko" -> "하단 메뉴 테두리"
            else -> "Bottom menu outline"
        }

    val bottomBarOutlineSubtitle: String
        get() = when (languageCode) {
            "ru" -> "Добавить тонкую настраиваемую обводку вокруг нижнего меню навигации"
            "fr" -> "Ajouter une fine bordure réglable autour de la barre de navigation"
            "ko" -> "하단 탐색 메뉴 주위에 은은하고 조절 가능한 테두리를 추가합니다"
            else -> "Add a subtle configurable border around the floating bottom navigation pill"
        }

    val goToArtist: String
        get() = when (languageCode) {
            "ru" -> "Перейти к исполнителю"
            "fr" -> "Voir l’artiste"
            "ko" -> "아티스트로 이동"
            else -> "Go to artist"
        }

    val chooseArtistTitle: String
        get() = when (languageCode) {
            "ru" -> "Выберите исполнителя"
            "fr" -> "Choisir un artiste"
            "ko" -> "아티스트 선택"
            else -> "Choose artist"
        }

    val artistNotFoundNotice: String
        get() = when (languageCode) {
            "ru" -> "Не удалось найти этого исполнителя в Apple Music."
            "fr" -> "Impossible de trouver cet artiste sur Apple Music."
            "ko" -> "Apple Music에서 이 아티스트를 찾을 수 없습니다."
            else -> "Could not find this artist on Apple Music."
        }

    val downloadsCompactView: String
        get() = when (languageCode) {
            "ru" -> "Компактный режим"
            "fr" -> "Mode compact"
            "ko" -> "컴팩트 보기"
            else -> "Compact view"
        }

    val downloadsFullView: String
        get() = when (languageCode) {
            "ru" -> "Полный режим"
            "fr" -> "Mode complet"
            "ko" -> "전체 보기"
            else -> "Full view"
        }

    val aboutAlbum: String
        get() = when (languageCode) {
            "ru" -> "Об альбоме"
            "fr" -> "À propos de l’album"
            "ko" -> "앨범 정보"
            else -> "About album"
        }

    val albumDetailsTitle: String
        get() = when (languageCode) {
            "ru" -> "Сведения об альбоме"
            "fr" -> "Détails de l’album"
            "ko" -> "앨범 세부 정보"
            else -> "Album details"
        }

    val showInAppleMusic: String
        get() = when (languageCode) {
            "ru" -> "Показать в Apple Music"
            "fr" -> "Afficher dans Apple Music"
            "ko" -> "Apple Music에서 보기"
            else -> "Show in Apple Music"
        }

    val openOnAppleMusicWeb: String
        get() = when (languageCode) {
            "ru" -> "Открыть в Apple Music"
            "fr" -> "Ouvrir sur Apple Music"
            "ko" -> "Apple Music에서 열기"
            else -> "Open in Apple Music"
        }

    val albumNotFoundInAppleMusic: String
        get() = when (languageCode) {
            "ru" -> "Не удалось найти этот альбом в Apple Music."
            "fr" -> "Impossible de trouver cet album sur Apple Music."
            "ko" -> "Apple Music에서 이 앨범을 찾을 수 없습니다."
            else -> "Could not find this album on Apple Music."
        }

    val totalDurationLabel: String
        get() = when (languageCode) {
            "ru" -> "Длительность"
            "fr" -> "Durée"
            "ko" -> "재생 시간"
            else -> "Duration"
        }

    val tracksLabel: String
        get() = when (languageCode) {
            "ru" -> "Треки"
            "fr" -> "Titres"
            "ko" -> "트랙"
            else -> "Tracks"
        }

    val releaseTypeSingle: String
        get() = when (languageCode) {
            "ru" -> "Сингл"
            "fr" -> "Single"
            "ko" -> "싱글"
            else -> "Single"
        }

    val editorialNotesLabel: String
        get() = when (languageCode) {
            "ru" -> "Описание"
            "fr" -> "Notes éditoriales"
            "ko" -> "에디터 노트"
            else -> "Editorial notes"
        }

    val loadingAlbumInfo: String
        get() = when (languageCode) {
            "ru" -> "Загрузка сведений…"
            "fr" -> "Chargement des infos…"
            "ko" -> "앨범 정보 불러오는 중…"
            else -> "Loading album info…"
        }

    fun albumOfflineSummary(downloaded: Int, total: Int, bytesText: String): String = when (languageCode) {
        "ru" -> "Загружено $downloaded из $total · $bytesText"
        "fr" -> "$downloaded sur $total téléchargés · $bytesText"
        "ko" -> "${total}곡 중 ${downloaded}곡 다운로드됨 · $bytesText"
        else -> "$downloaded of $total downloaded · $bytesText"
    }

    val albumNotDownloaded: String
        get() = when (languageCode) {
            "ru" -> "Не загружен на это устройство"
            "fr" -> "Non téléchargé sur cet appareil"
            "ko" -> "이 기기에 다운로드되지 않음"
            else -> "Not downloaded on this device"
        }

    val libraryAlbumsSearchPlaceholder: String
        get() = when (languageCode) {
            "ru" -> "Поиск альбомов по названию или артисту…"
            "fr" -> "Rechercher par titre ou artiste…"
            "ko" -> "제목 또는 아티스트로 앨범 검색…"
            else -> "Search albums by title or artist…"
        }

    val noMatchingAlbumsTitle: String
        get() = when (languageCode) {
            "ru" -> "Альбомы не найдены"
            "fr" -> "Aucun album correspondant"
            "ko" -> "일치하는 앨범 없음"
            else -> "No matching albums"
        }

    fun noMatchingLibraryAlbumsMessage(term: String): String = when (languageCode) {
        "ru" -> "В медиатеке нет альбомов по запросу «$term»."
        "fr" -> "Aucun album de votre bibliothèque ne correspond à « $term »."
        "ko" -> "보관함에서 \"$term\"과(와) 일치하는 앨범이 없습니다."
        else -> "No albums in your library match \"$term\"."
    }

    val loadAlbumFromAppleMusic: String
        get() = when (languageCode) {
            "ru" -> "Загрузить все треки из Apple Music"
            "fr" -> "Charger tous les titres depuis Apple Music"
            "ko" -> "Apple Music에서 전체 트랙 불러오기"
            else -> "Load full tracklist from Apple Music"
        }

    val showLibraryTracksOnly: String
        get() = when (languageCode) {
            "ru" -> "Только треки из медиатеки"
            "fr" -> "Titres de la bibliothèque uniquement"
            "ko" -> "보관함 트랙만 보기"
            else -> "Show library tracks only"
        }

    val fullAppleMusicTracklistTitle: String
        get() = when (languageCode) {
            "ru" -> "Полный список Apple Music"
            "fr" -> "Liste complète Apple Music"
            "ko" -> "Apple Music 전체 트랙"
            else -> "Full Apple Music tracklist"
        }

    val notOnDeviceTag: String
        get() = when (languageCode) {
            "ru" -> "Не на устройстве"
            "fr" -> "Pas sur l’appareil"
            "ko" -> "기기에 없음"
            else -> "Not on device"
        }

    val notInLibraryTag: String
        get() = when (languageCode) {
            "ru" -> "Нет в медиатеке"
            "fr" -> "Hors bibliothèque"
            "ko" -> "보관함에 없음"
            else -> "Not in library"
        }

    val inLibraryTag: String
        get() = when (languageCode) {
            "ru" -> "В медиатеке"
            "fr" -> "Dans la bibliothèque"
            "ko" -> "보관함에 있음"
            else -> "In library"
        }

    fun albumDeviceComparisonSummary(onDevice: Int, notOnDevice: Int, notInLibrary: Int): String = when (languageCode) {
        "ru" -> buildList {
            add("На устройстве: $onDevice")
            add("Не на устройстве: $notOnDevice")
            if (notInLibrary > 0) add("Нет в медиатеке: $notInLibrary")
        }.joinToString(" · ")
        "fr" -> buildList {
            add("Sur l’appareil : $onDevice")
            add("Absents : $notOnDevice")
            if (notInLibrary > 0) add("Hors bibliothèque : $notInLibrary")
        }.joinToString(" · ")
        "ko" -> buildList {
            add("기기에 저장됨: ${onDevice}곡")
            add("기기에 없음: ${notOnDevice}곡")
            if (notInLibrary > 0) add("보관함에 없음: ${notInLibrary}곡")
        }.joinToString(" · ")
        else -> buildList {
            add("$onDevice on device")
            add("$notOnDevice not on device")
            if (notInLibrary > 0) add("$notInLibrary not in library")
        }.joinToString(" · ")
    }

    fun addAllToLibraryWithCount(count: Int): String = when (languageCode) {
        "ru" -> "Добавить все в медиатеку ($count)"
        "fr" -> "Tout ajouter à la bibliothèque ($count)"
        "ko" -> "모두 보관함에 추가 ($count)"
        else -> "Add all to library ($count)"
    }

    fun addedSongsToLibraryNotice(count: Int): String = when (languageCode) {
        "ru" -> "Добавлено в медиатеку: $count"
        "fr" -> "$count titre(s) ajouté(s) à la bibliothèque"
        "ko" -> "보관함에 ${count}곡 추가됨"
        else -> if (count == 1) "Added 1 song to library" else "Added $count songs to library"
    }

    val allAlbumTracksAlreadyInLibrary: String
        get() = when (languageCode) {
            "ru" -> "Все треки этого альбома уже есть в медиатеке."
            "fr" -> "Tous les titres de cet album sont déjà dans votre bibliothèque."
            "ko" -> "이 앨범의 모든 트랙이 이미 보관함에 있습니다."
            else -> "All tracks from this album are already in your library."
        }

    val outputBluetoothHalSuffix: String
        get() = when (languageCode) {
            "ru" -> "Bluetooth HAL; кодек LDAC/aptX/AAC управляется системой"
            "fr" -> "HAL Bluetooth ; codec LDAC/aptX/AAC géré par le système"
            "ko" -> "Bluetooth HAL · LDAC/aptX/AAC 코덱은 시스템에서 관리"
            else -> "Bluetooth HAL; LDAC/aptX/AAC managed by system"
        }

    val outputBluetoothCodecsSystemNote: String
        get() = when (languageCode) {
            "ru" -> "A2DP (LDAC / LHDC / aptX / AAC — выбор системы)"
            "fr" -> "A2DP (LDAC / LHDC / aptX / AAC — géré par le système)"
            "ko" -> "A2DP (LDAC / LHDC / aptX / AAC — 시스템 설정)"
            else -> "A2DP (LDAC / LHDC / aptX / AAC — system)"
        }

    val qualitySupportedCodecsLabel: String
        get() = when (languageCode) {
            "ru" -> "Кодеки"
            "fr" -> "Formats"
            "ko" -> "지원 코덱"
            else -> "Codecs"
        }

    val qualityHardwareCapsLabel: String
        get() = when (languageCode) {
            "ru" -> "Параметры"
            "fr" -> "Capacités"
            "ko" -> "하드웨어"
            else -> "Hardware"
        }

    val outputDeviceUsbHeadset: String
        get() = when (languageCode) {
            "ru" -> "USB-гарнитура"
            "fr" -> "Casque USB"
            "ko" -> "USB 헤드셋"
            else -> "USB headset"
        }

    val outputDeviceWiredHeadset: String
        get() = when (languageCode) {
            "ru" -> "Проводная гарнитура"
            "fr" -> "Kit mains libres filaire"
            "ko" -> "유선 헤드셋"
            else -> "Wired headset"
        }

    val outputDeviceDigitalLine: String
        get() = when (languageCode) {
            "ru" -> "Цифровой выход"
            "fr" -> "Sortie numérique"
            "ko" -> "디지털 출력"
            else -> "Digital audio out"
        }

    val outputDeviceLineOut: String
        get() = when (languageCode) {
            "ru" -> "Линейный выход (AUX)"
            "fr" -> "Sortie ligne (AUX)"
            "ko" -> "라인 출력 (AUX)"
            else -> "Line out (AUX)"
        }

    val outputPreferredMixer: String
        get() = when (languageCode) {
            "ru" -> "Запрошенный микшер"
            "fr" -> "Mixeur demandé"
            "ko" -> "요청한 믹서"
            else -> "Requested mixer"
        }

    val outputSpatialAudioBadge: String
        get() = when (languageCode) {
            "ru" -> "Spatial Audio"
            "fr" -> "Audio spatial"
            "ko" -> "공간 음향"
            else -> "Spatial Audio"
        }

    val outputBluetoothManagedBySystem: String
        get() = when (languageCode) {
            "ru" -> "Управляется Bluetooth (LDAC / LHDC / aptX / AAC)"
            "fr" -> "Géré par Bluetooth (LDAC / LHDC / aptX / AAC)"
            "ko" -> "Bluetooth에서 관리 (LDAC / LHDC / aptX / AAC)"
            else -> "Managed by Bluetooth (LDAC / LHDC / aptX / AAC)"
        }

    val outputBluetoothDisclaimer: String
        get() = when (languageCode) {
            "ru" -> "Android скрывает активный Bluetooth-кодек и разрядность от приложений (показывая заглушку 16-bit / 48 kHz). Реальный кодек (LDAC / LHDC / aptX / AAC) задаётся в настройках Bluetooth; Sonora передаёт в микшер Float 32-bit PCM."
            "fr" -> "Android masque aux apps le codec et la résolution Bluetooth A2DP actifs (en renvoyant un profil virtuel 16-bit / 48 kHz). Le vrai codec (LDAC / LHDC / aptX / AAC) se règle dans les paramètres Bluetooth ; Sonora envoie du PCM Float 32-bit au mixeur."
            "ko" -> "Android는 앱에 실제 Bluetooth A2DP 코덱과 비트 심도를 공개하지 않고 가상의 16-bit / 48 kHz 값만 반환합니다. 실제 LDAC / LHDC / aptX / AAC 음질은 Bluetooth 설정에서 관리되며, Sonora는 시스템 믹서에 Float 32-bit PCM을 전송합니다."
            else -> "Android hides the active Bluetooth A2DP codec and sample rate from apps (exposing only a virtual 16-bit / 48 kHz stub). Actual LDAC / LHDC / aptX / AAC quality is controlled in Bluetooth settings; Sonora sends Float 32-bit PCM to the system mixer."
        }

    val openBluetoothSettings: String
        get() = when (languageCode) {
            "ru" -> "Настройки Bluetooth"
            "fr" -> "Paramètres Bluetooth"
            "ko" -> "Bluetooth 설정"
            else -> "Bluetooth settings"
        }

    val allSongs: String
        get() = when (languageCode) {
            "ru" -> "Все треки"
            "fr" -> "Tous les titres"
            "ko" -> "모든 노래"
            else -> "All songs"
        }

    fun showMoreTopTracks(total: Int): String = when (languageCode) {
        "ru" -> "Показать все топ-треки ($total)"
        "fr" -> "Afficher plus de titres ($total)"
        "ko" -> "인기곡 더 보기 ($total)"
        else -> "Show more top tracks ($total)"
    }

    val showLess: String
        get() = when (languageCode) {
            "ru" -> "Свернуть"
            "fr" -> "Réduire"
            "ko" -> "접기"
            else -> "Show less"
        }

    val aboutArtistTitle: String
        get() = when (languageCode) {
            "ru" -> "Об исполнителе"
            "fr" -> "À propos de l’artiste"
            "ko" -> "아티스트 정보"
            else -> "About artist"
        }

    val readMore: String
        get() = when (languageCode) {
            "ru" -> "Читать далее"
            "fr" -> "Lire la suite"
            "ko" -> "더 보기"
            else -> "Read more"
        }

    val loadMoreSongs: String
        get() = when (languageCode) {
            "ru" -> "Загрузить ещё"
            "fr" -> "Charger plus"
            "ko" -> "더 불러오기"
            else -> "Load more"
        }

    val artistOriginLabel: String
        get() = when (languageCode) {
            "ru" -> "Откуда"
            "fr" -> "Origine"
            "ko" -> "출신"
            else -> "Origin"
        }

    val artistFormedLabel: String
        get() = when (languageCode) {
            "ru" -> "Основан / с"
            "fr" -> "Depuis"
            "ko" -> "활동 시작"
            else -> "Formed"
        }

    fun albumsLayoutToggleLabel(currentlyGrid: Boolean): String = when (languageCode) {
        "ru" -> if (currentlyGrid) "Показать альбомы списком" else "Показать альбомы сеткой"
        "fr" -> if (currentlyGrid) "Afficher les albums en liste" else "Afficher les albums en grille"
        "ko" -> if (currentlyGrid) "앨범을 목록으로 보기" else "앨범을 그리드로 보기"
        else -> if (currentlyGrid) "Show albums as list" else "Show albums as grid"
    }

    // ── Listening History ────────────────────────────────────────
    val tabHistory: String
        get() = when (languageCode) {
            "ru" -> "История"
            "fr" -> "Historique"
            "ko" -> "기록"
            else -> "History"
        }

    val listeningHistoryTitle: String
        get() = when (languageCode) {
            "ru" -> "История прослушиваний"
            "fr" -> "Historique d’écoute"
            "ko" -> "재생 기록"
            else -> "Listening history"
        }

    val historyRecentTab: String
        get() = when (languageCode) {
            "ru" -> "Недавние"
            "fr" -> "Récents"
            "ko" -> "최근"
            else -> "Recent"
        }

    val historyMostPlayedTab: String
        get() = when (languageCode) {
            "ru" -> "Чаще всего"
            "fr" -> "Les plus écoutés"
            "ko" -> "자주 들은 곡"
            else -> "Most played"
        }

    val historySearchPlaceholder: String
        get() = when (languageCode) {
            "ru" -> "Поиск в истории…"
            "fr" -> "Rechercher dans l’historique…"
            "ko" -> "기록 검색…"
            else -> "Search history…"
        }

    val noHistoryYet: String
        get() = when (languageCode) {
            "ru" -> "История прослушиваний пуста"
            "fr" -> "Aucun historique d’écoute"
            "ko" -> "재생 기록이 없습니다"
            else -> "No listening history yet"
        }

    val noHistoryMessage: String
        get() = when (languageCode) {
            "ru" -> "Прослушанные треки появятся здесь с датой и количеством прослушиваний."
            "fr" -> "Les titres que vous écoutez apparaîtront ici avec la date et le nombre d’écoutes."
            "ko" -> "감상한 곡들이 날짜와 재생 횟수와 함께 여기에 표시됩니다."
            else -> "Songs you listen to will appear here with the date and how many times you played them."
        }

    val noHistorySearchResults: String
        get() = when (languageCode) {
            "ru" -> "В истории ничего не найдено"
            "fr" -> "Aucun titre correspondant dans l’historique"
            "ko" -> "기록에서 일치하는 곡이 없습니다"
            else -> "No matching tracks in history"
        }

    val clearHistory: String
        get() = when (languageCode) {
            "ru" -> "Очистить историю"
            "fr" -> "Effacer l’historique"
            "ko" -> "기록 지우기"
            else -> "Clear history"
        }

    val clearHistoryConfirmTitle: String
        get() = when (languageCode) {
            "ru" -> "Очистить историю прослушиваний?"
            "fr" -> "Effacer l’historique d’écoute ?"
            "ko" -> "재생 기록을 지울까요?"
            else -> "Clear listening history?"
        }

    val clearHistoryConfirmMessage: String
        get() = when (languageCode) {
            "ru" -> "Все сохранённые даты и счётчики прослушиваний на этом устройстве будут удалены."
            "fr" -> "Toutes les dates et compteurs d’écoute enregistrés sur cet appareil seront supprimés."
            "ko" -> "이 기기에 저장된 모든 재생 날짜와 재생 횟수가 삭제됩니다."
            else -> "This removes all saved listening dates and play counts on this device."
        }

    val removeFromHistory: String
        get() = when (languageCode) {
            "ru" -> "Убрать из истории"
            "fr" -> "Retirer de l’historique"
            "ko" -> "기록에서 제거"
            else -> "Remove from history"
        }

    val historyClearedNotice: String
        get() = when (languageCode) {
            "ru" -> "История прослушиваний очищена"
            "fr" -> "Historique d’écoute effacé"
            "ko" -> "재생 기록을 지웠습니다"
            else -> "Listening history cleared"
        }

    val findInHistory: String
        get() = when (languageCode) {
            "ru" -> "Найти в истории"
            "fr" -> "Voir dans l’historique"
            "ko" -> "기록에서 찾기"
            else -> "Find in History"
        }

    fun playCountText(count: Int): String = when (languageCode) {
        "ru" -> {
            val mod100 = kotlin.math.abs(count) % 100
            val mod10 = mod100 % 10
            val word = when {
                mod100 in 11..14 -> "раз"
                mod10 in 2..4 -> "раза"
                else -> "раз"
            }
            "$count $word"
        }
        "fr" -> if (count == 1) "1 écoute" else "$count écoutes"
        "ko" -> "${count}회"
        else -> if (count == 1) "1 play" else "$count plays"
    }

    fun historySummary(totalPlays: Int, uniqueTracks: Int): String = when (languageCode) {
        "ko" -> "총 ${playCountText(totalPlays)} · ${trackCountText(uniqueTracks)}"
        else -> "${playCountText(totalPlays)} · ${trackCountText(uniqueTracks)}"
    }

    fun historyDayPlaysBadge(dayPlays: Int, isToday: Boolean): String = when (languageCode) {
        "ru" -> if (isToday) "${dayPlays}× сегодня" else "${dayPlays}× в этот день"
        "fr" -> if (isToday) "${dayPlays}× aujourd’hui" else "${dayPlays}× ce jour-là"
        "ko" -> if (isToday) "오늘 ${dayPlays}회" else "이날 ${dayPlays}회"
        else -> if (isToday) "${dayPlays}× today" else "${dayPlays}× that day"
    }

    private fun historyLocale(): Locale = when (languageCode) {
        "ru" -> Locale.forLanguageTag("ru")
        "fr" -> Locale.FRENCH
        "ko" -> Locale.KOREAN
        else -> Locale.ENGLISH
    }

    fun formatHistoryDayHeader(
        dayStartMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: java.util.TimeZone = java.util.TimeZone.getDefault(),
    ): String {
        val locale = historyLocale()
        val calNow = java.util.Calendar.getInstance(timeZone).apply { timeInMillis = nowMs }
        val calDay = java.util.Calendar.getInstance(timeZone).apply { timeInMillis = dayStartMs }
        val sameDay = calNow.get(java.util.Calendar.YEAR) == calDay.get(java.util.Calendar.YEAR) &&
            calNow.get(java.util.Calendar.DAY_OF_YEAR) == calDay.get(java.util.Calendar.DAY_OF_YEAR)
        val calYesterday = java.util.Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMs
            add(java.util.Calendar.DAY_OF_YEAR, -1)
        }
        val yesterday = calYesterday.get(java.util.Calendar.YEAR) == calDay.get(java.util.Calendar.YEAR) &&
            calYesterday.get(java.util.Calendar.DAY_OF_YEAR) == calDay.get(java.util.Calendar.DAY_OF_YEAR)
        val sameYear = calNow.get(java.util.Calendar.YEAR) == calDay.get(java.util.Calendar.YEAR)

        return when {
            sameDay -> when (languageCode) {
                "ru" -> "Сегодня"
                "fr" -> "Aujourd’hui"
                "ko" -> "오늘"
                else -> "Today"
            }
            yesterday -> when (languageCode) {
                "ru" -> "Вчера"
                "fr" -> "Hier"
                "ko" -> "어제"
                else -> "Yesterday"
            }
            sameYear -> {
                val pattern = when (languageCode) {
                    "ru" -> "EEE, d MMM"
                    "fr" -> "EEE d MMM"
                    "ko" -> "M월 d일 (E)"
                    else -> "EEE, MMM d"
                }
                val fmt = java.text.SimpleDateFormat(pattern, locale).apply { this.timeZone = timeZone }
                fmt.format(java.util.Date(dayStartMs)).replaceFirstChar { ch ->
                    if (ch.isLowerCase()) ch.titlecase(locale) else ch.toString()
                }
            }
            else -> {
                val pattern = when (languageCode) {
                    "ru" -> "d MMM yyyy"
                    "fr" -> "d MMM yyyy"
                    "ko" -> "yyyy년 M월 d일"
                    else -> "MMM d, yyyy"
                }
                val fmt = java.text.SimpleDateFormat(pattern, locale).apply { this.timeZone = timeZone }
                fmt.format(java.util.Date(dayStartMs))
            }
        }
    }

    fun formatHistoryTime(
        timestampMs: Long,
        timeZone: java.util.TimeZone = java.util.TimeZone.getDefault(),
    ): String {
        val fmt = java.text.SimpleDateFormat("HH:mm", historyLocale()).apply { this.timeZone = timeZone }
        return fmt.format(java.util.Date(timestampMs))
    }

    fun formatHistoryDateTime(
        timestampMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: java.util.TimeZone = java.util.TimeZone.getDefault(),
    ): String {
        if (timestampMs <= 0L) return ""
        val locale = historyLocale()
        val calNow = java.util.Calendar.getInstance(timeZone).apply { timeInMillis = nowMs }
        val calThen = java.util.Calendar.getInstance(timeZone).apply { timeInMillis = timestampMs }
        val sameDay = calNow.get(java.util.Calendar.YEAR) == calThen.get(java.util.Calendar.YEAR) &&
            calNow.get(java.util.Calendar.DAY_OF_YEAR) == calThen.get(java.util.Calendar.DAY_OF_YEAR)
        val calYesterday = java.util.Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMs
            add(java.util.Calendar.DAY_OF_YEAR, -1)
        }
        val yesterday = calYesterday.get(java.util.Calendar.YEAR) == calThen.get(java.util.Calendar.YEAR) &&
            calYesterday.get(java.util.Calendar.DAY_OF_YEAR) == calThen.get(java.util.Calendar.DAY_OF_YEAR)
        val sameYear = calNow.get(java.util.Calendar.YEAR) == calThen.get(java.util.Calendar.YEAR)
        val timeText = formatHistoryTime(timestampMs, timeZone)

        return when {
            sameDay -> when (languageCode) {
                "ru" -> "Сегодня, $timeText"
                "fr" -> "Aujourd’hui, $timeText"
                "ko" -> "오늘 $timeText"
                else -> "Today, $timeText"
            }
            yesterday -> when (languageCode) {
                "ru" -> "Вчера, $timeText"
                "fr" -> "Hier, $timeText"
                "ko" -> "어제 $timeText"
                else -> "Yesterday, $timeText"
            }
            sameYear -> {
                val pattern = when (languageCode) {
                    "ru" -> "d MMM, HH:mm"
                    "fr" -> "d MMM, HH:mm"
                    "ko" -> "M월 d일 HH:mm"
                    else -> "MMM d, HH:mm"
                }
                java.text.SimpleDateFormat(pattern, locale).apply { this.timeZone = timeZone }
                    .format(java.util.Date(timestampMs))
            }
            else -> {
                val pattern = when (languageCode) {
                    "ru" -> "d MMM yyyy · HH:mm"
                    "fr" -> "d MMM yyyy · HH:mm"
                    "ko" -> "yyyy.MM.dd HH:mm"
                    else -> "MMM d, yyyy · HH:mm"
                }
                java.text.SimpleDateFormat(pattern, locale).apply { this.timeZone = timeZone }
                    .format(java.util.Date(timestampMs))
            }
        }
    }

    // ── Bottom bar tab visibility & Settings quick access ────────
    val bottomBarTabsTitle: String
        get() = when (languageCode) {
            "ru" -> "Вкладки нижней панели"
            "fr" -> "Onglets de la barre inférieure"
            "ko" -> "하단 바 탭"
            else -> "Bottom bar tabs"
        }

    val showDownloadsInBottomBarTitle: String
        get() = when (languageCode) {
            "ru" -> "Показывать «Загрузки» на нижней панели"
            "fr" -> "Afficher Téléchargements dans la barre"
            "ko" -> "하단 바에 다운로드 표시"
            else -> "Show Downloads in bottom bar"
        }

    val showDownloadsInBottomBarSubtitle: String
        get() = when (languageCode) {
            "ru" -> "Если выключено, «Загрузки» перемещаются в Настройки"
            "fr" -> "Si désactivé, Téléchargements est accessible dans les Paramètres"
            "ko" -> "끄면 설정에서 다운로드에 접근할 수 있습니다"
            else -> "When off, Downloads moves to Settings"
        }

    val showHistoryInBottomBarTitle: String
        get() = when (languageCode) {
            "ru" -> "Показывать «Историю» на нижней панели"
            "fr" -> "Afficher Historique dans la barre"
            "ko" -> "하단 바에 재생 기록 표시"
            else -> "Show History in bottom bar"
        }

    val showHistoryInBottomBarSubtitle: String
        get() = when (languageCode) {
            "ru" -> "Если выключено, «История прослушиваний» перемещается в Настройки"
            "fr" -> "Si désactivé, l’Historique d’écoute est accessible dans les Paramètres"
            "ko" -> "끄면 설정에서 재생 기록에 접근할 수 있습니다"
            else -> "When off, Listening history moves to Settings"
        }

    val settingsQuickAccessSection: String
        get() = when (languageCode) {
            "ru" -> "Быстрый доступ"
            "fr" -> "Accès rapide"
            "ko" -> "빠른 접근"
            else -> "Quick access"
        }

    // ── Playback transitions: silence/white-noise skip & crossfade ─
    val playbackTransitionsSectionTitle: String
        get() = when (languageCode) {
            "ru" -> "Переходы и тишина"
            "fr" -> "Transitions et silence"
            "ko" -> "트랙 전환 및 무음"
            else -> "Transitions & silence"
        }

    val skipTrailingNoiseTitle: String
        get() = when (languageCode) {
            "ru" -> "Обрезать тишину и белый шум в конце"
            "fr" -> "Couper le silence et le bruit blanc final"
            "ko" -> "곡 끝 무음 및 화이트 노이즈 건너뛰기"
            else -> "Skip trailing silence & white noise"
        }

    val skipTrailingNoiseSubtitle: String
        get() = when (languageCode) {
            "ru" -> "Переходить к следующему треку, если в концовке остаётся только тишина или ровный белый шум"
            "fr" -> "Passe automatiquement au titre suivant lorsqu’il ne reste que du silence ou du bruit blanc à la fin"
            "ko" -> "곡 끝에 무음이나 일정한 화이트 노이즈만 남으면 자동으로 다음 곡으로 넘어갑니다"
            else -> "Transition to the next song when only silence or steady white noise remains at the end"
        }

    val crossfadeTitle: String
        get() = when (languageCode) {
            "ru" -> "Плавный переход (Crossfade)"
            "fr" -> "Fondu enchaîné (Crossfade)"
            "ko" -> "크로스페이드"
            else -> "Crossfade"
        }

    val crossfadeSubtitle: String
        get() = when (languageCode) {
            "ru" -> "Плавно смешивать конец одного трека с началом следующего"
            "fr" -> "Enchaîne en douceur la fin d’un titre avec le début du suivant"
            "ko" -> "한 곡의 끝과 다음 곡의 시작을 부드럽게 겹쳐서 전환합니다"
            else -> "Smoothly blend the end of one song into the start of the next"
        }

    fun crossfadeDurationLabel(seconds: Int): String = if (seconds <= 0) {
        when (languageCode) {
            "ru" -> "Выкл."
            "fr" -> "Désactivé"
            "ko" -> "끄기"
            else -> "Off"
        }
    } else {
        when (languageCode) {
            "ru" -> "$seconds с"
            "fr" -> "$seconds s"
            "ko" -> "${seconds}초"
            else -> "$seconds s"
        }
    }

    fun crossfadeSummaryShort(seconds: Int): String = when (languageCode) {
        "ru" -> "Кроссфейд ${seconds}с"
        "fr" -> "Fondu ${seconds}s"
        "ko" -> "크로스페이드 ${seconds}초"
        else -> "Crossfade ${seconds}s"
    }

    val progressWhiteNoiseTail: String
        get() = when (languageCode) {
            "ru" -> "Белый шум в конце"
            "fr" -> "Bruit blanc final"
            "ko" -> "화이트 노이즈 구간"
            else -> "White noise tail"
        }

    val progressSilenceTail: String
        get() = when (languageCode) {
            "ru" -> "Тишина в конце"
            "fr" -> "Silence final"
            "ko" -> "무음 구간"
            else -> "Silence tail"
        }

    val progressSkippingWhiteNoise: String
        get() = when (languageCode) {
            "ru" -> "Пропуск белого шума…"
            "fr" -> "Passage du bruit blanc…"
            "ko" -> "화이트 노이즈 건너뛰는 중…"
            else -> "Skipping white noise…"
        }

    val progressSkippingSilence: String
        get() = when (languageCode) {
            "ru" -> "Пропуск тишины…"
            "fr" -> "Passage du silence…"
            "ko" -> "무음 건너뛰는 중…"
            else -> "Skipping silence…"
        }

    fun progressCrossfading(nextTitle: String): String = when (languageCode) {
        "ru" -> if (nextTitle.isNotBlank()) "Переход → $nextTitle" else "Плавный переход…"
        "fr" -> if (nextTitle.isNotBlank()) "Fondu → $nextTitle" else "Fondu enchaîné…"
        "ko" -> if (nextTitle.isNotBlank()) "전환 → $nextTitle" else "크로스페이드 중…"
        else -> if (nextTitle.isNotBlank()) "Crossfading → $nextTitle" else "Crossfading…"
    }

    // ── Add to Playlist membership indicators ────────────────────
    val inPlaylistStatus: String
        get() = when (languageCode) {
            "ru" -> "В плейлисте"
            "fr" -> "Dans la playlist"
            "ko" -> "플레이리스트에 있음"
            else -> "In playlist"
        }

    val notInPlaylistStatus: String
        get() = when (languageCode) {
            "ru" -> "Нет в плейлисте"
            "fr" -> "Pas dans la playlist"
            "ko" -> "없음"
            else -> "Not in playlist"
        }

    val checkingPlaylistMembership: String
        get() = when (languageCode) {
            "ru" -> "Проверка…"
            "fr" -> "Vérification…"
            "ko" -> "확인 중…"
            else -> "Checking…"
        }

    val alreadyInPlaylistTitle: String
        get() = when (languageCode) {
            "ru" -> "Уже в плейлисте"
            "fr" -> "Déjà dans la playlist"
            "ko" -> "이미 추가된 곡"
            else -> "Already in playlist"
        }

    fun alreadyInPlaylistMessage(trackTitle: String, playlistTitle: String): String = when (languageCode) {
        "ru" -> "Трек «$trackTitle» уже есть в плейлисте «$playlistTitle». Добавить его ещё раз?"
        "fr" -> "« $trackTitle » figure déjà dans « $playlistTitle ». L’ajouter à nouveau ?"
        "ko" -> "\"$trackTitle\" 곡은 이미 \"$playlistTitle\"에 있습니다. 다시 추가할까요?"
        else -> "\"$trackTitle\" is already in \"$playlistTitle\". Add it again?"
    }

    val addAnyway: String
        get() = when (languageCode) {
            "ru" -> "Добавить ещё раз"
            "fr" -> "Ajouter quand même"
            "ko" -> "그래도 추가"
            else -> "Add anyway"
        }
}

val EnglishStrings = SonoraStrings(
    languageCode = "en",
    tabHome = "Home",
    tabSearch = "Search",
    tabLibrary = "Library",
    tabDownloads = "Downloads",
    settings = "Settings",
    back = "Back",
    close = "Close",
    cancel = "Cancel",
    save = "Save",
    create = "Create",
    delete = "Delete",
    retry = "Retry",
    dismiss = "Dismiss",
    hide = "Hide",
    later = "Later",
    clear = "Clear",
    seeAll = "See all",
    moreOptions = "More options",
    selected = "Selected",
    play = "Play",
    pause = "Pause",
    shuffle = "Shuffle",
    previous = "Previous",
    next = "Next",
    signIn = "Sign in",
    signOut = "Sign out",
    download = "Download",
    removeAll = "Remove all",
    removeDownload = "Remove download",
    removeAllDownloads = "Remove all downloads",
    aboutSong = "About song",
    addToLibrary = "Add to library",
    addToPlaylist = "Add to playlist",
    newPlaylist = "New playlist",
    editPlaylist = "Edit playlist",
    deletePlaylist = "Delete playlist",
    changeCover = "Change cover",
    copyPath = "Copy path",
    copied = "Copied",
    openGitHub = "Open GitHub",
    viewOnGitHub = "View on GitHub",
    installUpdate = "Install update",
    checkForUpdates = "Check for updates",
    checkAgain = "Check again",

    listenNow = "Listen Now",
    appleMusicCharts = "Apple Music charts",
    settingsSubtitle = "Audio, theme & updates",
    signInSubtitle = "Unlock full tracks & library",
    loadingHome = "Loading Home…",
    topSongs = "Top Songs",
    topAlbums = "Top Albums",
    topPlaylists = "Top Playlists",
    recentlyPlayed = "Recently Played",
    recentlyAdded = "Recently Added",
    nothingRecentlyAddedMessage = "Albums and playlists you add to your library will appear here.",
    yourLibrary = "Your Library",
    chartRankOne = "CHART #1",
    playFullChart = "Play full chart",
    noChartsYet = "No charts yet",
    noChartsMessage = "Apple Music returned no charts for this storefront. Try another storefront in Settings.",
    syncHome = "Sync home",
    syncCharts = "Sync charts",

    searchPlaceholder = "Songs, albums, playlists, artists",
    clearSearch = "Clear search",
    searchingAppleMusic = "Searching Apple Music…",
    recentSearches = "Recent searches",
    searchAppleMusicTitle = "Search Apple Music",
    searchAppleMusicMessage = "Find songs by title or artist, then play them in full once signed in — or as preview clips before that.",
    songs = "Songs",
    albums = "Albums",
    playlists = "Playlists",
    artists = "Artists",
    artist = "Artist",
    noResultsHint = "Try a different spelling, a shorter query, or switch storefront in Settings.",

    signInForLibraryTitle = "Sign in to view your library",
    signInForLibraryMessage = "Your Apple Music playlists, saved songs and albums appear here once signed in.",
    loadingLibrary = "Loading library…",
    noPlaylistsYet = "No playlists yet",
    noPlaylistsMessage = "Create a playlist here or add playlists in Apple Music to see them synced.",
    noLibrarySongsYet = "No library songs yet",
    noLibrarySongsMessage = "Songs you add to your Apple Music library will appear here.",
    noLibraryAlbumsYet = "No library albums yet",
    noLibraryAlbumsMessage = "Albums saved in your Apple Music library will appear here.",
    downloadAllSongs = "Download all songs",
    sortBy = "Sort by",
    restoreHiddenPlaylists = "Restore hidden playlists",
    createPlaylistCta = "Create playlist",

    downloadsSubtitleSaved = "saved",
    removeAllDownloadsTitle = "Remove all downloads?",
    signInForOfflineTitle = "Sign in for full offline tracks",
    signInForOfflineMessage = "Full offline tracks need an Apple Music web session. Preview clips can already be saved without signing in.",
    inProgress = "In progress",
    noDownloadsYet = "No downloads yet",
    noDownloadsMessage = "Tap the download icon on any song to save it for offline playback along with its lyrics.",
    savedOnDevice = "Saved on this device",
    offlineAudio = "Offline audio",
    downloadedAudio = "Downloaded audio",
    needsOnlineLicense = "Internet required for license check",
    licenseConnectionError = "The audio is saved, but the playback license couldn’t be verified. Reconnect and press Play.",
    previewClip = "Preview clip",
    lyricsLabel = "Lyrics",
    queued = "Queued",
    downloading = "Downloading…",
    downloadFailed = "Download failed",

    downloadPlaylist = "Download playlist",
    downloadAlbum = "Download album",
    removeFromPlaylist = "Remove from playlist",
    endOfQueue = "End of queue",
    upNext = "Up next",
    tracksWord = "tracks",

    nowPlaying = "Now Playing",
    nothingPlaying = "Nothing playing",
    nothingPlayingMessage = "Pick a song from Home, Search or your Library to start listening.",
    audioQualityTitle = "Audio Quality",
    audioQualityInfo = "Audio quality info",
    audioQualityPending = "Stream details will appear once audio starts decoding.",
    qualitySource = "Source",
    qualityProcessing = "Processing",
    qualityTranscodedOnDevice = "Transcoded on device",
    qualityOriginalStream = "Original stream",
    qualityCodec = "Codec",
    qualityBitrate = "Bitrate",
    qualitySampleRate = "Sample rate",
    qualityBitDepth = "Bit depth",
    qualityChannels = "Channels",
    channelMono = "Mono",
    channelStereo = "Stereo",
    findInPlaylist = "Find in playlist",
    findInAlbum = "Find in album",
    findInLibrarySongs = "Find in Library songs",
    findInChart = "Find in chart",
    findInDownloads = "Find in Downloads",
    searchingPlaylists = "Searching playlists…",
    downloadSongAndLyrics = "Download song & lyrics",
    retryDownload = "Retry download",
    loadingLyrics = "Loading lyrics…",
    noLyricsAvailable = "No lyrics available",
    noLyricsMessage = "Apple Music and LRCLIB did not return lyrics for this song.",
    lyricsSavedOffline = "Saved offline",
    lyricsTapToSeek = "Tap any line to seek",

    sectionAccount = "Account",
    sectionAudioPlayback = "Audio & Playback",
    sectionAppearancePlayer = "Appearance & Player",
    sectionCatalog = "Catalog",
    sectionUpdatesAbout = "Updates & About",
    signedIn = "Signed in",
    signInAccountPrompt = "Sign in to unlock full tracks, library & downloads",
    signOutConfirmTitle = "Sign out of Apple Music?",
    signOutConfirmMessage = "This removes the saved web session and scraped developer token from this device. Downloads and preferences stay.",
    subscription = "Subscription",
    subActive = "Active",
    subInactive = "Inactive",
    subChecking = "Checking…",
    subUnavailable = "Unavailable",
    subNotReported = "Not reported",
    subIndividual = "Individual",
    subFamily = "Family",
    subStudent = "Student",
    catalogPlayback = "Catalog playback",
    fullTracks = "Full tracks",
    previewClipsOnly = "Preview clips only",
    sessionSaved = "Session saved",
    streamingQuality = "Streaming quality",
    downloadQuality = "Download quality",
    showDownloadQualityBadgeTitle = "Show downloaded quality on songs",
    showDownloadQualityBadgeSubtitle = "Display a compact quality tag (e.g. AAC 256k, FLAC) next to the offline icon",
    bestTag = "Best",
    theme = "Theme",
    themeSystem = "System",
    themeLight = "Light",
    themeDark = "Dark",
    language = "Language",
    languageSystemDefault = "System default",
    chooseLanguage = "Choose language",
    dynamicColor = "Dynamic color",
    dynamicColorSubtitle = "Adapt app colors to your wallpaper",
    dynamicColorUnsupported = "Requires Android 12 or newer",
    artworkBgTitle = "Artwork-matched player background",
    artworkBgSubtitle = "Tint the fullscreen player with colors from the song cover",
    animateBgTitle = "Animate player background",
    animateBgSubtitle = "Slowly transform and blend across the song cover's colors",
    progressBarTitle = "Player progress bar",
    progressBarSubtitle = "Choose the seek bar style in the fullscreen player, including Material 3 Expressive linear and wavy progress.",
    progressStyleSlider = "Slider",
    progressStyleLinear = "Linear",
    progressStyleWavy = "Wavy",
    progressStyleBold = "Bold",
    progressStyleSegmented = "Segments",
    progressStyleDotted = "Dots",
    appIcon = "App icon",
    storefront = "Storefront",
    storefrontRegionHint = "Charts & catalog region",
    chooseStorefront = "Choose storefront",
    checkUpdatesStartupTitle = "Check for updates on open",
    checkUpdatesStartupSubtitle = "Automatically check GitHub Releases when opening Sonora",
    checkingReleases = "Checking GitHub Releases…",
    upToDate = "Up to date",
    updateAvailableGeneric = "A newer version of Sonora is available on GitHub.",
    readyToInstallTitle = "Ready to install",
    readyToInstallMessage = "The update APK has finished downloading.",
    aboutFooter = "Native Material 3 Expressive player for Apple Music. Web sign-in stays on Apple's page and sessions are encrypted with Android Keystore. Not affiliated with Apple Inc.",

    signInCardTitle = "Sign in with Apple ID",
    signInCardMessage = "Play full Apple Music tracks, browse your library playlists, and download songs for offline listening.",
    somethingWentWrong = "Something went wrong",
    noInternet = "No internet connection",
    lookForArtwork = "Look for artwork",
    searchingArtwork = "Searching artwork…",
    noArtworkFound = "No matching artwork found.",
    artworkSearchFailed = "Could not search for artwork.",
    artworkApplyFailed = "Could not save that artwork.",
    artworkUpdated = "Artwork updated",
    syncFailedPrefix = "Sync failed",
    createNewPlaylist = "Create new playlist",
    createAndAdd = "Create & add",
    noLibraryPlaylistsHint = "No library playlists yet. Create one above.",
    playlistNameLabel = "Playlist name",
    playlistDescriptionLabel = "Description (optional)",
    pickCover = "Pick cover",
    resetCover = "Reset cover",
    fileAndStorage = "File & Storage",
    trackCredits = "Credits",
    trackDetails = "Track Details",
    statusLabel = "Status",
    sizeLabel = "Size",
    downloadedLabel = "Downloaded",
    protectionLabel = "Protection",
    savedOfflineLabel = "Saved offline",
    noteLabel = "Note",
    locationOnDevice = "Location on device",
    mainFileLabel = "Main file",
    notDownloadedStreamingOnly = "Not downloaded (streaming only)",
    loadingCredits = "Loading song credits…",
    creditsOfflineUnavailable = "Credits unavailable offline.",
    signInWithApple = "Sign in with Apple",
    secureWebSignIn = "music.apple.com · secure web sign-in",
    loadingAppleSignIn = "Loading Apple's sign-in page…",
    verifyingWithApple = "Verifying with Apple Music…",
    reloadPage = "Reload page",

    sortDefault = "Default",
    sortRecentlyAdded = "Recently Added",
    sortLastModified = "Last Modified",
    sortTitle = "Title",
    sortArtist = "Artist",
    sortAlbum = "Album",

    qualityStandardLabel = "Standard",
    qualityStandardDetail = "AAC · 128 kbps · balanced data & quality",
    qualityHighLabel = "High Quality",
    qualityHighDetail = "AAC 256 kbps · Fast & compatible",
    qualityLosslessLabel = "Lossless",
    qualityLosslessDetail = "ALAC up to 24-bit / 48 kHz",
    qualityHiResLabel = "Hi-Res Lossless",
    qualityHiResDetail = "ALAC up to 24-bit / 192 kHz",
)

val RussianStrings = SonoraStrings(
    languageCode = "ru",
    tabHome = "Главная",
    tabSearch = "Поиск",
    tabLibrary = "Медиатека",
    tabDownloads = "Загрузки",
    settings = "Настройки",
    back = "Назад",
    close = "Закрыть",
    cancel = "Отмена",
    save = "Сохранить",
    create = "Создать",
    delete = "Удалить",
    retry = "Повторить",
    dismiss = "Скрыть",
    hide = "Свернуть",
    later = "Позже",
    clear = "Очистить",
    seeAll = "Все",
    moreOptions = "Ещё",
    selected = "Выбрано",
    play = "Слушать",
    pause = "Пауза",
    shuffle = "Перемешать",
    previous = "Назад",
    next = "Далее",
    signIn = "Войти",
    signOut = "Выйти",
    download = "Скачать",
    removeAll = "Удалить все",
    removeDownload = "Удалить загрузку",
    removeAllDownloads = "Удалить все загрузки",
    aboutSong = "О треке",
    addToLibrary = "В медиатеку",
    addToPlaylist = "В плейлист",
    newPlaylist = "Новый плейлист",
    editPlaylist = "Изменить плейлист",
    deletePlaylist = "Удалить плейлист",
    changeCover = "Изменить обложку",
    copyPath = "Копировать путь",
    copied = "Скопировано",
    openGitHub = "Открыть GitHub",
    viewOnGitHub = "Открыть на GitHub",
    installUpdate = "Установить обновление",
    checkForUpdates = "Проверить обновления",
    checkAgain = "Проверить снова",

    listenNow = "Слушать",
    appleMusicCharts = "Чарты Apple Music",
    settingsSubtitle = "Звук, тема и обновления",
    signInSubtitle = "Полные треки и медиатека",
    loadingHome = "Загрузка главной…",
    topSongs = "Топ треков",
    topAlbums = "Топ альбомов",
    topPlaylists = "Топ плейлистов",
    recentlyPlayed = "Недавно прослушанное",
    recentlyAdded = "Недавно добавленные",
    nothingRecentlyAddedMessage = "Альбомы и плейлисты, добавленные в медиатеку, появятся здесь.",
    yourLibrary = "Ваша медиатека",
    chartRankOne = "ЧАРТ №1",
    playFullChart = "Слушать весь чарт",
    noChartsYet = "Чартов пока нет",
    noChartsMessage = "Apple Music не вернул чарты для этого региона. Попробуйте выбрать другой регион в настройках.",
    syncHome = "Обновить главную",
    syncCharts = "Обновить чарты",

    searchPlaceholder = "Треки, альбомы, плейлисты, артисты",
    clearSearch = "Очистить поиск",
    searchingAppleMusic = "Поиск в Apple Music…",
    recentSearches = "Недавние запросы",
    searchAppleMusicTitle = "Поиск в Apple Music",
    searchAppleMusicMessage = "Ищите треки по названию или исполнителю. После входа доступно полное воспроизведение, а без входа — отрывки.",
    songs = "Песни",
    albums = "Альбомы",
    playlists = "Плейлисты",
    artists = "Исполнители",
    artist = "Исполнитель",
    noResultsHint = "Попробуйте другой запрос, проверьте написание или смените регион в настройках.",

    signInForLibraryTitle = "Войдите, чтобы открыть медиатеку",
    signInForLibraryMessage = "Ваши плейлисты, сохранённые треки и альбомы из Apple Music появятся здесь после входа.",
    loadingLibrary = "Загрузка медиатеки…",
    noPlaylistsYet = "Плейлистов пока нет",
    noPlaylistsMessage = "Создайте плейлист здесь или добавьте плейлисты в Apple Music.",
    noLibrarySongsYet = "Треков пока нет",
    noLibrarySongsMessage = "Треки, добавленные в вашу медиатеку Apple Music, появятся здесь.",
    noLibraryAlbumsYet = "Альбомов пока нет",
    noLibraryAlbumsMessage = "Альбомы из вашей медиатеки Apple Music появятся здесь.",
    downloadAllSongs = "Скачать все треки",
    sortBy = "Сортировка",
    restoreHiddenPlaylists = "Восстановить скрытые плейлисты",
    createPlaylistCta = "Создать плейлист",

    downloadsSubtitleSaved = "сохр.",
    removeAllDownloadsTitle = "Удалить все загрузки?",
    signInForOfflineTitle = "Войдите для полных офлайн-треков",
    signInForOfflineMessage = "Для загрузки полных треков нужна веб-сессия Apple Music. Отрывки можно сохранять и без входа.",
    inProgress = "Загружается",
    noDownloadsYet = "Загрузок пока нет",
    noDownloadsMessage = "Нажмите на значок загрузки рядом с любым треком, чтобы сохранить его и текст для прослушивания без сети.",
    savedOnDevice = "Сохранено на устройстве",
    offlineAudio = "Офлайн-аудио",
    downloadedAudio = "Загруженное аудио",
    needsOnlineLicense = "Для проверки лицензии нужен интернет",
    licenseConnectionError = "Трек сохранён, но проверить лицензию не удалось. Подключитесь к интернету и нажмите «Слушать».",
    previewClip = "Отрывок",
    lyricsLabel = "Текст",
    queued = "В очереди",
    downloading = "Загрузка…",
    downloadFailed = "Ошибка загрузки",

    downloadPlaylist = "Скачать плейлист",
    downloadAlbum = "Скачать альбом",
    removeFromPlaylist = "Удалить из плейлиста",
    endOfQueue = "Конец очереди",
    upNext = "Далее",
    tracksWord = "треков",

    nowPlaying = "Сейчас играет",
    nothingPlaying = "Ничего не воспроизводится",
    nothingPlayingMessage = "Выберите трек на Главной, в Поиске или Медиатеке, чтобы начать прослушивание.",
    audioQualityTitle = "Качество звука",
    audioQualityInfo = "О качестве звука",
    audioQualityPending = "Параметры потока появятся после начала декодирования.",
    qualitySource = "Источник",
    qualityProcessing = "Обработка",
    qualityTranscodedOnDevice = "Перекодировано на устройстве",
    qualityOriginalStream = "Исходный поток",
    qualityCodec = "Кодек",
    qualityBitrate = "Битрейт",
    qualitySampleRate = "Частота",
    qualityBitDepth = "Разрядность",
    qualityChannels = "Каналы",
    channelMono = "Моно",
    channelStereo = "Стерео",
    findInPlaylist = "Найти в плейлисте",
    findInAlbum = "Найти в альбоме",
    findInLibrarySongs = "Найти в треках медиатеки",
    findInChart = "Найти в чарте",
    findInDownloads = "Найти в загрузках",
    searchingPlaylists = "Поиск в плейлистах…",
    downloadSongAndLyrics = "Скачать трек и текст",
    retryDownload = "Повторить загрузку",
    loadingLyrics = "Загрузка текста…",
    noLyricsAvailable = "Текст недоступен",
    noLyricsMessage = "Apple Music и LRCLIB не нашли текст для этого трека.",
    lyricsSavedOffline = "Сохранено офлайн",
    lyricsTapToSeek = "Нажмите на строку для перемотки",

    sectionAccount = "Аккаунт",
    sectionAudioPlayback = "Аудио и воспроизведение",
    sectionAppearancePlayer = "Оформление и плеер",
    sectionCatalog = "Каталог",
    sectionUpdatesAbout = "Обновления и о приложении",
    signedIn = "Вход выполнен",
    signInAccountPrompt = "Войдите для доступа к полным трекам, медиатеке и загрузкам",
    signOutConfirmTitle = "Выйти из Apple Music?",
    signOutConfirmMessage = "Сохранённая веб-сессия будет удалена с устройства. Загрузки и настройки сохранятся.",
    subscription = "Подписка",
    subActive = "Активна",
    subInactive = "Неактивна",
    subChecking = "Проверка…",
    subUnavailable = "Недоступно",
    subNotReported = "Не указано",
    subIndividual = "Индивидуальная",
    subFamily = "Семейная",
    subStudent = "Студенческая",
    catalogPlayback = "Воспроизведение каталога",
    fullTracks = "Полные треки",
    previewClipsOnly = "Только отрывки",
    sessionSaved = "Сессия сохранена",
    streamingQuality = "Качество стриминга",
    downloadQuality = "Качество загрузок",
    showDownloadQualityBadgeTitle = "Показывать качество загруженных треков",
    showDownloadQualityBadgeSubtitle = "Отображать компактную метку качества (AAC 256k, FLAC) рядом со значком загрузки",
    bestTag = "Лучшее",
    theme = "Тема",
    themeSystem = "Системная",
    themeLight = "Светлая",
    themeDark = "Тёмная",
    language = "Язык",
    languageSystemDefault = "Как в системе",
    chooseLanguage = "Выберите язык",
    dynamicColor = "Динамические цвета",
    dynamicColorSubtitle = "Подстраивать цвета интерфейса под обои",
    dynamicColorUnsupported = "Требуется Android 12 или новее",
    artworkBgTitle = "Фон плеера под обложку",
    artworkBgSubtitle = "Окрашивать полноэкранный плеер в цвета обложки трека",
    animateBgTitle = "Анимация фона плеера",
    animateBgSubtitle = "Плавные переливы цветов, подобранных из обложки",
    progressBarTitle = "Шкала воспроизведения",
    progressBarSubtitle = "Выберите стиль полосы прогресса в полноэкранном плеере, включая линейную и волнистую Material 3 Expressive.",
    progressStyleSlider = "Ползунок",
    progressStyleLinear = "Линия",
    progressStyleWavy = "Волна",
    progressStyleBold = "Жирная",
    progressStyleSegmented = "Сегменты",
    progressStyleDotted = "Точки",
    appIcon = "Иконка приложения",
    storefront = "Регион каталога",
    storefrontRegionHint = "Регион чартов и каталога",
    chooseStorefront = "Выберите регион",
    checkUpdatesStartupTitle = "Проверять обновления при открытии",
    checkUpdatesStartupSubtitle = "Автоматически проверять релизы на GitHub при открытии Sonora",
    checkingReleases = "Проверка релизов на GitHub…",
    upToDate = "Установлена последняя версия",
    updateAvailableGeneric = "На GitHub доступна новая версия Sonora.",
    readyToInstallTitle = "Готово к установке",
    readyToInstallMessage = "APK-файл обновления успешно загружен.",
    aboutFooter = "Нативный плеер для Apple Music в стиле Material 3 Expressive. Веб-вход проходит на странице Apple, сессии шифруются в Android Keystore. Не связано с Apple Inc.",

    signInCardTitle = "Войдите с Apple ID",
    signInCardMessage = "Слушайте полные треки Apple Music, открывайте свои плейлисты и сохраняйте музыку для офлайн-прослушивания.",
    somethingWentWrong = "Что-то пошло не так",
    noInternet = "Нет подключения к интернету",
    lookForArtwork = "Найти обложку",
    searchingArtwork = "Поиск обложки…",
    noArtworkFound = "Подходящая обложка не найдена.",
    artworkSearchFailed = "Не удалось найти обложку.",
    artworkApplyFailed = "Не удалось сохранить обложку.",
    artworkUpdated = "Обложка обновлена",
    syncFailedPrefix = "Ошибка синхронизации",
    createNewPlaylist = "Создать новый плейлист",
    createAndAdd = "Создать и добавить",
    noLibraryPlaylistsHint = "Плейлистов пока нет. Создайте новый выше.",
    playlistNameLabel = "Название плейлиста",
    playlistDescriptionLabel = "Описание (необязательно)",
    pickCover = "Выбрать обложку",
    resetCover = "Сбросить обложку",
    fileAndStorage = "Файл и хранилище",
    trackCredits = "Участники и авторы",
    trackDetails = "Детали трека",
    statusLabel = "Статус",
    sizeLabel = "Размер",
    downloadedLabel = "Загружено",
    protectionLabel = "Защита",
    savedOfflineLabel = "Сохранено офлайн",
    noteLabel = "Примечание",
    locationOnDevice = "Расположение на устройстве",
    mainFileLabel = "Основной файл",
    notDownloadedStreamingOnly = "Не загружено (только стриминг)",
    loadingCredits = "Загрузка сведений о треке…",
    creditsOfflineUnavailable = "Сведения недоступны без сети.",
    signInWithApple = "Вход с Apple ID",
    secureWebSignIn = "music.apple.com · безопасный веб-вход",
    loadingAppleSignIn = "Загрузка страницы входа Apple…",
    verifyingWithApple = "Проверка сессии Apple Music…",
    reloadPage = "Обновить страницу",

    sortDefault = "По умолчанию",
    sortRecentlyAdded = "Недавно добавленные",
    sortLastModified = "По дате изменения",
    sortTitle = "По названию",
    sortArtist = "По исполнителю",
    sortAlbum = "По альбому",

    qualityStandardLabel = "Стандартное",
    qualityStandardDetail = "AAC · 128 кбит/с · баланс трафика и качества",
    qualityHighLabel = "Высокое",
    qualityHighDetail = "AAC 256 кбит/с · Быстро и совместимо",
    qualityLosslessLabel = "Lossless",
    qualityLosslessDetail = "ALAC до 24 бит / 48 кГц",
    qualityHiResLabel = "Hi-Res Lossless",
    qualityHiResDetail = "ALAC до 24 бит / 192 кГц",
)

val FrenchStrings = SonoraStrings(
    languageCode = "fr",
    tabHome = "Accueil",
    tabSearch = "Rechercher",
    tabLibrary = "Bibliothèque",
    tabDownloads = "Téléchargements",
    settings = "Paramètres",
    back = "Retour",
    close = "Fermer",
    cancel = "Annuler",
    save = "Enregistrer",
    create = "Créer",
    delete = "Supprimer",
    retry = "Réessayer",
    dismiss = "Fermer",
    hide = "Masquer",
    later = "Plus tard",
    clear = "Effacer",
    seeAll = "Tout voir",
    moreOptions = "Plus d'options",
    selected = "Sélectionné",
    play = "Lire",
    pause = "Pause",
    shuffle = "Aléatoire",
    previous = "Précédent",
    next = "Suivant",
    signIn = "Se connecter",
    signOut = "Se déconnecter",
    download = "Télécharger",
    removeAll = "Tout supprimer",
    removeDownload = "Supprimer le téléchargement",
    removeAllDownloads = "Supprimer tous les téléchargements",
    aboutSong = "À propos du titre",
    addToLibrary = "Ajouter à la bibliothèque",
    addToPlaylist = "Ajouter à une playlist",
    newPlaylist = "Nouvelle playlist",
    editPlaylist = "Modifier la playlist",
    deletePlaylist = "Supprimer la playlist",
    changeCover = "Changer la pochette",
    copyPath = "Copier le chemin",
    copied = "Copié",
    openGitHub = "Ouvrir GitHub",
    viewOnGitHub = "Voir sur GitHub",
    installUpdate = "Installer la mise à jour",
    checkForUpdates = "Rechercher des mises à jour",
    checkAgain = "Vérifier à nouveau",

    listenNow = "Écouter",
    appleMusicCharts = "Classements Apple Music",
    settingsSubtitle = "Audio, thème et mises à jour",
    signInSubtitle = "Titres complets et bibliothèque",
    loadingHome = "Chargement de l'accueil…",
    topSongs = "Meilleurs titres",
    topAlbums = "Meilleurs albums",
    topPlaylists = "Meilleures playlists",
    recentlyPlayed = "Écoutés récemment",
    recentlyAdded = "Ajoutés récemment",
    nothingRecentlyAddedMessage = "Les albums et playlists ajoutés à votre bibliothèque apparaîtront ici.",
    yourLibrary = "Votre bibliothèque",
    chartRankOne = "N°1 DU CLASSEMENT",
    playFullChart = "Lire le classement",
    noChartsYet = "Aucun classement",
    noChartsMessage = "Apple Music n'a renvoyé aucun classement pour cette région. Essayez une autre région dans les paramètres.",
    syncHome = "Synchroniser l'accueil",
    syncCharts = "Synchroniser les classements",

    searchPlaceholder = "Titres, albums, playlists, artistes",
    clearSearch = "Effacer la recherche",
    searchingAppleMusic = "Recherche sur Apple Music…",
    recentSearches = "Recherches récentes",
    searchAppleMusicTitle = "Rechercher sur Apple Music",
    searchAppleMusicMessage = "Trouvez des titres par nom ou artiste, puis écoutez-les en entier une fois connecté — ou en aperçu avant.",
    songs = "Titres",
    albums = "Albums",
    playlists = "Playlists",
    artists = "Artistes",
    artist = "Artiste",
    noResultsHint = "Essayez une autre orthographe, une recherche plus courte ou changez de région dans les paramètres.",

    signInForLibraryTitle = "Connectez-vous pour voir votre bibliothèque",
    signInForLibraryMessage = "Vos playlists, titres et albums enregistrés dans Apple Music apparaîtront ici après connexion.",
    loadingLibrary = "Chargement de la bibliothèque…",
    noPlaylistsYet = "Aucune playlist",
    noPlaylistsMessage = "Créez une playlist ici ou ajoutez-en dans Apple Music pour les synchroniser.",
    noLibrarySongsYet = "Aucun titre enregistré",
    noLibrarySongsMessage = "Les titres ajoutés à votre bibliothèque Apple Music apparaîtront ici.",
    noLibraryAlbumsYet = "Aucun album enregistré",
    noLibraryAlbumsMessage = "Les albums ajoutés à votre bibliothèque Apple Music apparaîtront ici.",
    downloadAllSongs = "Télécharger tous les titres",
    sortBy = "Trier par",
    restoreHiddenPlaylists = "Restaurer les playlists masquées",
    createPlaylistCta = "Créer une playlist",

    downloadsSubtitleSaved = "enregistrés",
    removeAllDownloadsTitle = "Supprimer tous les téléchargements ?",
    signInForOfflineTitle = "Connectez-vous pour le mode hors ligne complet",
    signInForOfflineMessage = "Les titres complets hors ligne nécessitent une session Apple Music. Les aperçus peuvent être enregistrés sans connexion.",
    inProgress = "En cours",
    noDownloadsYet = "Aucun téléchargement",
    noDownloadsMessage = "Appuyez sur l'icône de téléchargement sur n'importe quel titre pour l'enregistrer avec ses paroles.",
    savedOnDevice = "Enregistré sur cet appareil",
    offlineAudio = "Audio hors ligne",
    downloadedAudio = "Audio téléchargé",
    needsOnlineLicense = "Internet requis pour vérifier la licence",
    licenseConnectionError = "Le titre est enregistré, mais la vérification de la licence a échoué. Reconnectez-vous et appuyez sur Lecture.",
    previewClip = "Aperçu",
    lyricsLabel = "Paroles",
    queued = "En attente",
    downloading = "Téléchargement…",
    downloadFailed = "Échec du téléchargement",

    downloadPlaylist = "Télécharger la playlist",
    downloadAlbum = "Télécharger l'album",
    removeFromPlaylist = "Retirer de la playlist",
    endOfQueue = "Fin de la file d'attente",
    upNext = "À suivre",
    tracksWord = "titres",

    nowPlaying = "Lecture en cours",
    nothingPlaying = "Aucune lecture en cours",
    nothingPlayingMessage = "Choisissez un titre dans Accueil, Rechercher ou Bibliothèque pour commencer l'écoute.",
    audioQualityTitle = "Qualité audio",
    audioQualityInfo = "Infos sur la qualité audio",
    audioQualityPending = "Les détails du flux s'afficheront dès le début du décodage.",
    qualitySource = "Source",
    qualityProcessing = "Traitement",
    qualityTranscodedOnDevice = "Transcodé sur l'appareil",
    qualityOriginalStream = "Flux d'origine",
    qualityCodec = "Codec",
    qualityBitrate = "Débit",
    qualitySampleRate = "Échantillonnage",
    qualityBitDepth = "Profondeur",
    qualityChannels = "Canaux",
    channelMono = "Mono",
    channelStereo = "Stéréo",
    findInPlaylist = "Trouver dans la playlist",
    findInAlbum = "Trouver dans l'album",
    findInLibrarySongs = "Trouver dans la bibliothèque",
    findInChart = "Trouver dans le classement",
    findInDownloads = "Trouver dans les téléchargements",
    searchingPlaylists = "Recherche dans les playlists…",
    downloadSongAndLyrics = "Télécharger titre et paroles",
    retryDownload = "Réessayer le téléchargement",
    loadingLyrics = "Chargement des paroles…",
    noLyricsAvailable = "Aucune parole disponible",
    noLyricsMessage = "Apple Music et LRCLIB n'ont renvoyé aucune parole pour ce titre.",
    lyricsSavedOffline = "Enregistré hors ligne",
    lyricsTapToSeek = "Appuyez sur une ligne pour avancer",

    sectionAccount = "Compte",
    sectionAudioPlayback = "Audio et lecture",
    sectionAppearancePlayer = "Apparence et lecteur",
    sectionCatalog = "Catalogue",
    sectionUpdatesAbout = "Mises à jour et à propos",
    signedIn = "Connecté",
    signInAccountPrompt = "Connectez-vous pour les titres complets, la bibliothèque et les téléchargements",
    signOutConfirmTitle = "Se déconnecter d'Apple Music ?",
    signOutConfirmMessage = "Cela supprime la session web enregistrée sur cet appareil. Vos téléchargements et préférences sont conservés.",
    subscription = "Abonnement",
    subActive = "Actif",
    subInactive = "Inactif",
    subChecking = "Vérification…",
    subUnavailable = "Indisponible",
    subNotReported = "Non renseigné",
    subIndividual = "Individuel",
    subFamily = "Famille",
    subStudent = "Étudiant",
    catalogPlayback = "Lecture du catalogue",
    fullTracks = "Titres complets",
    previewClipsOnly = "Aperçus uniquement",
    sessionSaved = "Session enregistrée",
    streamingQuality = "Qualité de streaming",
    downloadQuality = "Qualité de téléchargement",
    showDownloadQualityBadgeTitle = "Afficher la qualité des titres téléchargés",
    showDownloadQualityBadgeSubtitle = "Afficher une étiquette compacte (AAC 256k, FLAC) près de l'icône hors ligne",
    bestTag = "Meilleure",
    theme = "Thème",
    themeSystem = "Système",
    themeLight = "Clair",
    themeDark = "Sombre",
    language = "Langue",
    languageSystemDefault = "Langue du système",
    chooseLanguage = "Choisir la langue",
    dynamicColor = "Couleurs dynamiques",
    dynamicColorSubtitle = "Adapter les couleurs à votre fond d'écran",
    dynamicColorUnsupported = "Nécessite Android 12 ou plus récent",
    artworkBgTitle = "Arrière-plan assorti à la pochette",
    artworkBgSubtitle = "Teinter le lecteur plein écran avec les couleurs de la pochette",
    animateBgTitle = "Animer l'arrière-plan du lecteur",
    animateBgSubtitle = "Transition lente et fluide entre les couleurs de la pochette",
    progressBarTitle = "Barre de progression",
    progressBarSubtitle = "Choisissez le style de la barre de lecture, y compris linéaire et ondulée Material 3 Expressive.",
    progressStyleSlider = "Curseur",
    progressStyleLinear = "Linéaire",
    progressStyleWavy = "Ondulée",
    progressStyleBold = "Épaisse",
    progressStyleSegmented = "Segments",
    progressStyleDotted = "Points",
    appIcon = "Icône de l'application",
    storefront = "Catalogue régional",
    storefrontRegionHint = "Région des classements et du catalogue",
    chooseStorefront = "Choisir la région",
    checkUpdatesStartupTitle = "Vérifier les mises à jour à l'ouverture",
    checkUpdatesStartupSubtitle = "Vérifier automatiquement GitHub Releases à l'ouverture de Sonora",
    checkingReleases = "Vérification sur GitHub Releases…",
    upToDate = "À jour",
    updateAvailableGeneric = "Une nouvelle version de Sonora est disponible sur GitHub.",
    readyToInstallTitle = "Prêt à installer",
    readyToInstallMessage = "Le fichier APK de mise à jour est téléchargé.",
    aboutFooter = "Lecteur natif Material 3 Expressive pour Apple Music. La connexion web reste sur la page d'Apple et les sessions sont chiffrées via Android Keystore. Non affilié à Apple Inc.",

    signInCardTitle = "Se connecter avec l'identifiant Apple",
    signInCardMessage = "Écoutez les titres complets Apple Music, parcourez vos playlists et téléchargez pour l'écoute hors ligne.",
    somethingWentWrong = "Une erreur est survenue",
    noInternet = "Pas de connexion Internet",
    lookForArtwork = "Rechercher une pochette",
    searchingArtwork = "Recherche d'une pochette…",
    noArtworkFound = "Aucune pochette correspondante trouvée.",
    artworkSearchFailed = "Impossible de rechercher une pochette.",
    artworkApplyFailed = "Impossible d'enregistrer cette pochette.",
    artworkUpdated = "Pochette mise à jour",
    syncFailedPrefix = "Échec de la synchronisation",
    createNewPlaylist = "Créer une nouvelle playlist",
    createAndAdd = "Créer et ajouter",
    noLibraryPlaylistsHint = "Aucune playlist pour le moment. Créez-en une ci-dessus.",
    playlistNameLabel = "Nom de la playlist",
    playlistDescriptionLabel = "Description (facultatif)",
    pickCover = "Choisir une pochette",
    resetCover = "Réinitialiser la pochette",
    fileAndStorage = "Fichier et stockage",
    trackCredits = "Crédits",
    trackDetails = "Détails du titre",
    statusLabel = "Statut",
    sizeLabel = "Taille",
    downloadedLabel = "Téléchargé",
    protectionLabel = "Protection",
    savedOfflineLabel = "Enregistré hors ligne",
    noteLabel = "Note",
    locationOnDevice = "Emplacement sur l'appareil",
    mainFileLabel = "Fichier principal",
    notDownloadedStreamingOnly = "Non téléchargé (streaming uniquement)",
    loadingCredits = "Chargement des crédits…",
    creditsOfflineUnavailable = "Crédits indisponibles hors ligne.",
    signInWithApple = "Connexion avec Apple",
    secureWebSignIn = "music.apple.com · connexion web sécurisée",
    loadingAppleSignIn = "Chargement de la page de connexion Apple…",
    verifyingWithApple = "Vérification avec Apple Music…",
    reloadPage = "Recharger la page",

    sortDefault = "Par défaut",
    sortRecentlyAdded = "Ajoutés récemment",
    sortLastModified = "Modifiés récemment",
    sortTitle = "Titre",
    sortArtist = "Artiste",
    sortAlbum = "Album",

    qualityStandardLabel = "Standard",
    qualityStandardDetail = "AAC · 128 kbps · équilibre données et qualité",
    qualityHighLabel = "Haute qualité",
    qualityHighDetail = "AAC 256 kbps · Rapide et compatible",
    qualityLosslessLabel = "Lossless",
    qualityLosslessDetail = "ALAC jusqu'à 24 bits / 48 kHz",
    qualityHiResLabel = "Hi-Res Lossless",
    qualityHiResDetail = "ALAC jusqu'à 24 bits / 192 kHz",
)

val KoreanStrings = SonoraStrings(
    languageCode = "ko",
    tabHome = "홈",
    tabSearch = "검색",
    tabLibrary = "보관함",
    tabDownloads = "다운로드",
    settings = "설정",
    back = "뒤로",
    close = "닫기",
    cancel = "취소",
    save = "저장",
    create = "만들기",
    delete = "삭제",
    retry = "다시 시도",
    dismiss = "닫기",
    hide = "숨기기",
    later = "나중에",
    clear = "지우기",
    seeAll = "모두 보기",
    moreOptions = "더보기",
    selected = "선택됨",
    play = "재생",
    pause = "일시정지",
    shuffle = "셔플",
    previous = "이전",
    next = "다음",
    signIn = "로그인",
    signOut = "로그아웃",
    download = "다운로드",
    removeAll = "모두 삭제",
    removeDownload = "다운로드 삭제",
    removeAllDownloads = "모든 다운로드 삭제",
    aboutSong = "노래 정보",
    addToLibrary = "보관함에 추가",
    addToPlaylist = "플레이리스트에 추가",
    newPlaylist = "새 플레이리스트",
    editPlaylist = "플레이리스트 편집",
    deletePlaylist = "플레이리스트 삭제",
    changeCover = "커버 변경",
    copyPath = "경로 복사",
    copied = "복사됨",
    openGitHub = "GitHub 열기",
    viewOnGitHub = "GitHub에서 보기",
    installUpdate = "업데이트 설치",
    checkForUpdates = "업데이트 확인",
    checkAgain = "다시 확인",

    listenNow = "지금 듣기",
    appleMusicCharts = "Apple Music 차트",
    settingsSubtitle = "오디오, 테마 및 업데이트",
    signInSubtitle = "전체 트랙 및 보관함 이용",
    loadingHome = "홈 불러오는 중…",
    topSongs = "인기 곡",
    topAlbums = "인기 앨범",
    topPlaylists = "인기 플레이리스트",
    recentlyPlayed = "최근 재생한 항목",
    recentlyAdded = "최근 추가된 항목",
    nothingRecentlyAddedMessage = "보관함에 추가한 앨범과 재생목록이 여기에 표시됩니다.",
    yourLibrary = "내 보관함",
    chartRankOne = "차트 1위",
    playFullChart = "전체 차트 재생",
    noChartsYet = "차트 없음",
    noChartsMessage = "이 지역에 표시할 Apple Music 차트가 없습니다. 설정에서 다른 지역을 선택해 보세요.",
    syncHome = "홈 동기화",
    syncCharts = "차트 동기화",

    searchPlaceholder = "노래, 앨범, 플레이리스트, 아티스트",
    clearSearch = "검색어 지우기",
    searchingAppleMusic = "Apple Music 검색 중…",
    recentSearches = "최근 검색어",
    searchAppleMusicTitle = "Apple Music 검색",
    searchAppleMusicMessage = "제목이나 아티스트로 노래를 찾으세요. 로그인하면 전체 곡을, 로그인 전에는 미리듣기를 재생할 수 있습니다.",
    songs = "노래",
    albums = "앨범",
    playlists = "플레이리스트",
    artists = "아티스트",
    artist = "아티스트",
    noResultsHint = "철자를 확인하거나 더 짧은 검색어를 입력하거나 설정에서 지역을 변경해 보세요.",

    signInForLibraryTitle = "보관함을 보려면 로그인하세요",
    signInForLibraryMessage = "로그인하면 Apple Music 플레이리스트, 저장한 노래 및 앨범이 여기에 표시됩니다.",
    loadingLibrary = "보관함 불러오는 중…",
    noPlaylistsYet = "플레이리스트 없음",
    noPlaylistsMessage = "여기에서 새 플레이리스트를 만들거나 Apple Music에서 추가해 보세요.",
    noLibrarySongsYet = "보관함에 노래 없음",
    noLibrarySongsMessage = "Apple Music 보관함에 추가한 노래가 여기에 표시됩니다.",
    noLibraryAlbumsYet = "보관함에 앨범 없음",
    noLibraryAlbumsMessage = "Apple Music 보관함에 저장한 앨범이 여기에 표시됩니다.",
    downloadAllSongs = "모든 노래 다운로드",
    sortBy = "정렬 기준",
    restoreHiddenPlaylists = "숨긴 플레이리스트 복원",
    createPlaylistCta = "플레이리스트 만들기",

    downloadsSubtitleSaved = "저장됨",
    removeAllDownloadsTitle = "모든 다운로드를 삭제할까요?",
    signInForOfflineTitle = "전체 오프라인 트랙을 위해 로그인하세요",
    signInForOfflineMessage = "전체 곡을 오프라인으로 저장하려면 Apple Music 웹 세션이 필요합니다. 미리듣기는 로그인 없이도 저장할 수 있습니다.",
    inProgress = "진행 중",
    noDownloadsYet = "다운로드한 항목 없음",
    noDownloadsMessage = "노래 옆의 다운로드 아이콘을 누르면 가사와 함께 오프라인 재생용으로 저장됩니다.",
    savedOnDevice = "이 기기에 저장됨",
    offlineAudio = "오프라인 오디오",
    downloadedAudio = "다운로드된 오디오",
    needsOnlineLicense = "라이선스 확인에 인터넷 연결 필요",
    licenseConnectionError = "곡은 저장되었지만 라이선스를 확인할 수 없습니다. 인터넷에 연결하고 재생을 누르세요.",
    previewClip = "미리듣기",
    lyricsLabel = "가사",
    queued = "대기 중",
    downloading = "다운로드 중…",
    downloadFailed = "다운로드 실패",

    downloadPlaylist = "플레이리스트 다운로드",
    downloadAlbum = "앨범 다운로드",
    removeFromPlaylist = "플레이리스트에서 제거",
    endOfQueue = "재생 목록의 끝",
    upNext = "다음 재생",
    tracksWord = "곡",

    nowPlaying = "지금 재생 중",
    nothingPlaying = "재생 중인 곡 없음",
    nothingPlayingMessage = "홈, 검색 또는 보관함에서 노래를 선택해 재생하세요.",
    audioQualityTitle = "오디오 음질",
    audioQualityInfo = "오디오 음질 정보",
    audioQualityPending = "오디오 디코딩이 시작되면 스트림 정보가 표시됩니다.",
    qualitySource = "소스",
    qualityProcessing = "처리",
    qualityTranscodedOnDevice = "기기에서 변환됨",
    qualityOriginalStream = "원본 스트림",
    qualityCodec = "코덱",
    qualityBitrate = "비트레이트",
    qualitySampleRate = "샘플레이트",
    qualityBitDepth = "비트 심도",
    qualityChannels = "채널",
    channelMono = "모노",
    channelStereo = "스테레오",
    findInPlaylist = "플레이리스트에서 찾기",
    findInAlbum = "앨범에서 찾기",
    findInLibrarySongs = "보관함 노래에서 찾기",
    findInChart = "차트에서 찾기",
    findInDownloads = "다운로드에서 찾기",
    searchingPlaylists = "플레이리스트 검색 중…",
    downloadSongAndLyrics = "노래 및 가사 다운로드",
    retryDownload = "다운로드 다시 시도",
    loadingLyrics = "가사 불러오는 중…",
    noLyricsAvailable = "가사 없음",
    noLyricsMessage = "Apple Music과 LRCLIB에서 이 노래의 가사를 찾지 못했습니다.",
    lyricsSavedOffline = "오프라인 저장됨",
    lyricsTapToSeek = "가사를 탭해 이동",

    sectionAccount = "계정",
    sectionAudioPlayback = "오디오 및 재생",
    sectionAppearancePlayer = "외관 및 플레이어",
    sectionCatalog = "카탈로그",
    sectionUpdatesAbout = "업데이트 및 정보",
    signedIn = "로그인됨",
    signInAccountPrompt = "로그인하여 전체 곡, 보관함 및 다운로드를 이용하세요",
    signOutConfirmTitle = "Apple Music에서 로그아웃할까요?",
    signOutConfirmMessage = "이 기기에 저장된 웹 세션이 삭제됩니다. 다운로드한 파일과 설정은 유지됩니다.",
    subscription = "구독",
    subActive = "활성",
    subInactive = "비활성",
    subChecking = "확인 중…",
    subUnavailable = "확인 불가",
    subNotReported = "정보 없음",
    subIndividual = "개인",
    subFamily = "가족",
    subStudent = "대학생",
    catalogPlayback = "카탈로그 재생",
    fullTracks = "전체 곡",
    previewClipsOnly = "미리듣기만 가능",
    sessionSaved = "세션 저장일",
    streamingQuality = "스트리밍 음질",
    downloadQuality = "다운로드 음질",
    showDownloadQualityBadgeTitle = "다운로드된 음질 배지 표시",
    showDownloadQualityBadgeSubtitle = "오프라인 아이콘 옆에 음질 태그(예: AAC 256k, FLAC)를 표시합니다",
    bestTag = "최고",
    theme = "테마",
    themeSystem = "시스템",
    themeLight = "라이트",
    themeDark = "다크",
    language = "언어",
    languageSystemDefault = "시스템 기본값",
    chooseLanguage = "언어 선택",
    dynamicColor = "다이내믹 컬러",
    dynamicColorSubtitle = "배경화면에 맞춰 앱 색상을 자동 조정",
    dynamicColorUnsupported = "Android 12 이상 필요",
    artworkBgTitle = "앨범 커버 맞춤 배경",
    artworkBgSubtitle = "전체 화면 플레이어 배경을 앨범 커버 색상으로 채웁니다",
    animateBgTitle = "플레이어 배경 애니메이션",
    animateBgSubtitle = "앨범 커버 색상들을 부드럽게 전환하며 움직입니다",
    progressBarTitle = "플레이어 진행 바",
    progressBarSubtitle = "Material 3 Expressive 직선 및 물결 모양을 포함해 전체 화면 재생 바 스타일을 선택하세요.",
    progressStyleSlider = "슬라이더",
    progressStyleLinear = "직선",
    progressStyleWavy = "물결",
    progressStyleBold = "굵게",
    progressStyleSegmented = "구간",
    progressStyleDotted = "점",
    appIcon = "앱 아이콘",
    storefront = "스토어 지역",
    storefrontRegionHint = "차트 및 카탈로그 지역",
    chooseStorefront = "지역 선택",
    checkUpdatesStartupTitle = "앱 열 때 업데이트 확인",
    checkUpdatesStartupSubtitle = "Sonora를 열 때마다 자동으로 GitHub 릴리스를 확인합니다",
    checkingReleases = "GitHub 릴리스 확인 중…",
    upToDate = "최신 버전입니다",
    updateAvailableGeneric = "GitHub에 새 버전의 Sonora가 있습니다.",
    readyToInstallTitle = "설치 준비 완료",
    readyToInstallMessage = "업데이트 APK 다운로드가 완료되었습니다.",
    aboutFooter = "Apple Music용 네이티브 Material 3 Expressive 플레이어입니다. 웹 로그인은 Apple 페이지에서 진행되며 세션은 Android Keystore로 암호화됩니다. Apple Inc.와 제휴하지 않습니다.",

    signInCardTitle = "Apple ID로 로그인",
    signInCardMessage = "Apple Music 전체 곡을 재생하고, 보관함 플레이리스트를 탐색하며, 오프라인 감상을 위해 다운로드하세요.",
    somethingWentWrong = "문제가 발생했습니다",
    noInternet = "인터넷 연결 없음",
    lookForArtwork = "커버 찾기",
    searchingArtwork = "커버 검색 중…",
    noArtworkFound = "일치하는 커버를 찾지 못했습니다.",
    artworkSearchFailed = "커버를 검색하지 못했습니다.",
    artworkApplyFailed = "커버를 저장하지 못했습니다.",
    artworkUpdated = "커버가 업데이트되었습니다",
    syncFailedPrefix = "동기화 실패",
    createNewPlaylist = "새 플레이리스트 만들기",
    createAndAdd = "만들고 추가",
    noLibraryPlaylistsHint = "아직 플레이리스트가 없습니다. 위에서 새로 만드세요.",
    playlistNameLabel = "플레이리스트 이름",
    playlistDescriptionLabel = "설명 (선택 사항)",
    pickCover = "커버 선택",
    resetCover = "커버 초기화",
    fileAndStorage = "파일 및 저장소",
    trackCredits = "크레딧",
    trackDetails = "트랙 세부 정보",
    statusLabel = "상태",
    sizeLabel = "크기",
    downloadedLabel = "다운로드 날짜",
    protectionLabel = "보호",
    savedOfflineLabel = "오프라인 저장 항목",
    noteLabel = "메모",
    locationOnDevice = "기기 내 위치",
    mainFileLabel = "기본 파일",
    notDownloadedStreamingOnly = "다운로드되지 않음 (스트리밍 전용)",
    loadingCredits = "노래 크레딧 불러오는 중…",
    creditsOfflineUnavailable = "오프라인에서는 크레딧을 불러올 수 없습니다.",
    signInWithApple = "Apple로 로그인",
    secureWebSignIn = "music.apple.com · 보안 웹 로그인",
    loadingAppleSignIn = "Apple 로그인 페이지 불러오는 중…",
    verifyingWithApple = "Apple Music 세션 확인 중…",
    reloadPage = "새로고침",

    sortDefault = "기본값",
    sortRecentlyAdded = "최근 추가된 순",
    sortLastModified = "최근 수정된 순",
    sortTitle = "제목순",
    sortArtist = "아티스트순",
    sortAlbum = "앨범순",

    qualityStandardLabel = "표준",
    qualityStandardDetail = "AAC · 128 kbps · 데이터와 음질의 균형",
    qualityHighLabel = "고음질",
    qualityHighDetail = "AAC 256 kbps · 빠른 재생 및 높은 호환성",
    qualityLosslessLabel = "무손실",
    qualityLosslessDetail = "ALAC 최대 24비트 / 48 kHz",
    qualityHiResLabel = "고해상도 무손실",
    qualityHiResDetail = "ALAC 최대 24비트 / 192 kHz",
)

fun resolveAppLanguage(selected: AppLanguage, locale: Locale = Locale.getDefault()): AppLanguage {
    if (selected != AppLanguage.SYSTEM) return selected
    return when (locale.language.lowercase(Locale.US)) {
        "ru" -> AppLanguage.RUSSIAN
        "fr" -> AppLanguage.FRENCH
        "ko" -> AppLanguage.KOREAN
        else -> AppLanguage.ENGLISH
    }
}

fun stringsFor(selected: AppLanguage, locale: Locale = Locale.getDefault()): SonoraStrings =
    when (resolveAppLanguage(selected, locale)) {
        AppLanguage.RUSSIAN -> RussianStrings
        AppLanguage.FRENCH -> FrenchStrings
        AppLanguage.KOREAN -> KoreanStrings
        else -> EnglishStrings
    }

val LocalStrings = staticCompositionLocalOf { EnglishStrings }
