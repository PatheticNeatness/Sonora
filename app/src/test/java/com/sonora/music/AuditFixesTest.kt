package com.sonora.music

import android.content.pm.PackageInstaller
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.media3.common.C
import androidx.media3.common.Player
import com.sonora.music.api.AppleAttributes
import com.sonora.music.api.AppleMusicApi
import com.sonora.music.api.AppleResource
import com.sonora.music.core.Album
import com.sonora.music.core.AppPrefsBackup
import com.sonora.music.core.AppleSession
import com.sonora.music.core.ChromeBarEffect
import com.sonora.music.core.ChromeBarTintMode
import com.sonora.music.core.DEFAULT_MINI_PLAYER_BUTTONS
import com.sonora.music.core.DynamicColorStyle
import com.sonora.music.core.ExpressiveSeedPalette
import com.sonora.music.core.MiniPlayerButton
import com.sonora.music.core.normalizeMiniPlayerButtons
import com.sonora.music.core.OfflineKind
import com.sonora.music.core.OfflineTrack
import com.sonora.music.core.PlayerProgressBarStyle
import com.sonora.music.core.Playlist
import com.sonora.music.core.PlaylistSortOption
import com.sonora.music.core.Track
import com.sonora.music.core.artworkAt
import com.sonora.music.data.BACKUP_SCHEMA_VERSION
import com.sonora.music.data.BackupExportSource
import com.sonora.music.data.BackupManifest
import com.sonora.music.data.BackupOptions
import com.sonora.music.data.LibraryData
import com.sonora.music.data.MusicDiskCache
import com.sonora.music.data.PlaylistOverride
import com.sonora.music.data.PlaylistOverridesData
import com.sonora.music.data.applyFavoriteRollback
import com.sonora.music.data.backupJson
import com.sonora.music.data.cleanAppleBio
import com.sonora.music.data.extractArtistSearchCandidates
import com.sonora.music.data.inspectBackupStream
import com.sonora.music.data.isPortableOfflineTrack
import com.sonora.music.data.localFileUri
import com.sonora.music.data.readAndStageBackupArchive
import com.sonora.music.data.reconcileLibrary
import com.sonora.music.data.safeZipChild
import com.sonora.music.data.toPlaylist
import com.sonora.music.data.writeBackupArchive
import com.sonora.music.download.planDownloads
import com.sonora.music.download.preserveExtras
import com.sonora.music.download.shouldPreserveOldCover
import com.sonora.music.playback.MixerCandidate
import com.sonora.music.playback.PlaybackUiState
import com.sonora.music.playback.formatHardwareCapabilitiesSummary
import com.sonora.music.playback.formatSupportedHardwareCodecs
import com.sonora.music.playback.isBluetoothA2dpPlaceholder
import com.sonora.music.playback.selectPreferredMixerCandidate
import com.sonora.music.ui.AppNoticeBus
import com.sonora.music.ui.ArtworkColorPalette
import com.sonora.music.ui.ChromeBarColors
import com.sonora.music.ui.EnglishStrings
import com.sonora.music.ui.FrenchStrings
import com.sonora.music.ui.KoreanStrings
import com.sonora.music.ui.RussianStrings
import com.sonora.music.ui.bottomBarActivePillColors
import com.sonora.music.ui.buildRecentLibraryItems
import com.sonora.music.ui.buildSeedColorScheme
import com.sonora.music.ui.chromeBarColors
import com.sonora.music.ui.collectionDownloads
import com.sonora.music.ui.computeAppNoticeBottomPaddingDp
import com.sonora.music.ui.miniPlayerArtworkColors
import com.sonora.music.ui.miniPlayerOutlineBorder
import com.sonora.music.ui.formatAudioTrackEncoding
import com.sonora.music.ui.formatOutputRouteCapabilities
import com.sonora.music.ui.sortPlaylistsWithPinned
import com.sonora.music.update.AppReleaseInfo
import com.sonora.music.update.UpdateState
import com.sonora.music.update.afterStatus
import kotlinx.serialization.builtins.serializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.serialization.encodeToString

class AuditFixesTest {

    @Test
    fun artworkAtUpgradesConcreteAppleCdnSizesAndLeavesLocalUrisUntouched() {
        val concrete = "https://is1-ssl.mzstatic.com/image/thumb/Music124/v4/aa/bb/cc/cover.jpg/100x100bb.jpg?l=en-US"
        assertEquals(
            "https://is1-ssl.mzstatic.com/image/thumb/Music124/v4/aa/bb/cc/cover.jpg/1200x1200bb.jpg?l=en-US",
            artworkAt(concrete, 1200),
        )
        assertEquals(
            "https://is1-ssl.mzstatic.com/image/thumb/Music124/v4/aa/bb/cc/cover.jpg/200x200bb.jpg?l=en-US",
            artworkAt(concrete, 200),
        )

        val template = "http://is2-ssl.mzstatic.com/image/thumb/Music124/v4/aa/bb/cc/cover.jpg/{w}x{h}{c}.{f}"
        assertEquals(
            "https://is2-ssl.mzstatic.com/image/thumb/Music124/v4/aa/bb/cc/cover.jpg/1200x1200bb.jpg",
            artworkAt(template, 1200),
        )

        val localFile = "file:///data/user/0/com.sonora.music/files/offline/1/cover_1200.jpg?v=123"
        assertEquals(localFile, artworkAt(localFile, 200))
    }

    @Test
    fun libraryPlaylistWithoutTrackCountUsesUnknownSentinelAndPreservesPreviousCountOnReconcile() {
        val resource = AppleResource(
            id = "p.abc",
            type = "library-playlists",
            attributes = AppleAttributes(name = "My Mix", trackCount = 0),
        )
        val mapped = resource.toPlaylist(storefront = "us")
        assertEquals(-1, mapped.trackCount)

        val old = LibraryData(playlists = listOf(mapped.copy(trackCount = 42)))
        val failedRefresh = LibraryData(playlists = listOf(mapped))
        val reconciled = reconcileLibrary(old, failedRefresh)
        assertEquals(42, reconciled.playlists.single().trackCount)

        val confirmedEmpty = LibraryData(playlists = listOf(mapped.copy(trackCount = 0)))
        val reconciledEmpty = reconcileLibrary(old, confirmedEmpty)
        assertEquals(0, reconciledEmpty.playlists.single().trackCount)
    }

    @Test
    fun recentLibraryItemsDeduplicateKeysAndSortMostRecentFirst() {
        val playlists = listOf(
            Playlist(id = "p1", title = "Old Mix", dateAdded = "2026-01-01T00:00:00Z"),
            Playlist(id = "p1", title = "Old Mix Dup", dateAdded = "2026-01-01T00:00:00Z"),
            Playlist(id = "p2", title = "New Mix", dateAdded = "2026-05-01T00:00:00Z"),
        )
        val albums = listOf(
            Album(id = "a1", title = "Mid Album", artist = "Artist", dateAdded = "2026-03-01T00:00:00Z"),
            Album(id = "a1", title = "Mid Album Dup", artist = "Artist", dateAdded = "2026-03-01T00:00:00Z"),
        )
        val items = buildRecentLibraryItems(playlists, albums)
        assertEquals(listOf("playlist:p2", "album:a1", "playlist:p1"), items.map { it.key })
    }

    @Test
    fun sortPlaylistsWithPinnedKeepsPinnedOrderAboveSortedRest() {
        val playlists = listOf(
            Playlist(id = "a", title = "Charlie"),
            Playlist(id = "b", title = "Alpha"),
            Playlist(id = "c", title = "Bravo"),
        )
        val sorted = sortPlaylistsWithPinned(
            playlists = playlists,
            pinnedIds = listOf("c", "stale-id", "a"),
            option = PlaylistSortOption.TITLE_ASC,
        )
        assertEquals(listOf("c", "a", "b"), sorted.map { it.id })
    }

    @Test
    fun trackCountPluralizationAcrossLanguages() {
        assertEquals("1 track", EnglishStrings.trackCountText(1))
        assertEquals("0 tracks", EnglishStrings.trackCountText(0))
        assertEquals("5 tracks", EnglishStrings.trackCountText(5))

        assertEquals("1 titre", FrenchStrings.trackCountText(1))
        assertEquals("3 titres", FrenchStrings.trackCountText(3))

        assertEquals("1 трек", RussianStrings.trackCountText(1))
        assertEquals("2 трека", RussianStrings.trackCountText(2))
        assertEquals("5 треков", RussianStrings.trackCountText(5))
        assertEquals("11 треков", RussianStrings.trackCountText(11))
        assertEquals("21 трек", RussianStrings.trackCountText(21))

        assertEquals("1곡", KoreanStrings.trackCountText(1))
        assertEquals("12곡", KoreanStrings.trackCountText(12))
    }

    @Test
    fun coverPreservationDoesNotDowngradeHighResCoverButKeepsCustomUserCovers() {
        val root = Files.createTempDirectory("sonora-cover-test").toFile()
        try {
            val oldDir = File(root, "old").apply { mkdirs() }
            val newDir = File(root, "new").apply { mkdirs() }
            val track = Track(id = "1", title = "Song", artist = "Artist")

            // 1) Old 600px default cover must NOT overwrite freshly downloaded 1200px cover.
            val oldLowRes = File(oldDir, "cover.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
            val oldEntry = OfflineTrack(
                track = track,
                kind = OfflineKind.PREVIEW,
                dirName = "old",
                artworkUri = oldLowRes.toURI().toString(),
                artworkQuality = null,
            )
            val newHighRes = File(newDir, "cover_1200.jpg").apply { writeBytes(byteArrayOf(4, 5, 6)) }
            val newEntry = OfflineTrack(
                track = track,
                kind = OfflineKind.FULL,
                dirName = "new",
                artworkUri = newHighRes.toURI().toString(),
                artworkQuality = 1200,
            )
            assertFalse(shouldPreserveOldCover(oldEntry, newEntry, oldLowRes))

            // 2) Custom timestamped cover MUST be preserved and clean up the default cover in newDir.
            val customCover = File(oldDir, "cover_1200_1798400000000.jpg").apply { writeBytes(byteArrayOf(7, 8, 9)) }
            val oldCustomEntry = oldEntry.copy(artworkUri = customCover.toURI().toString(), artworkQuality = 1200)
            assertTrue(shouldPreserveOldCover(oldCustomEntry, newEntry, customCover))
            val copied = preserveExtras(oldDir, newDir, customCover)
            assertNotNull(copied)
            assertEquals(customCover.name, copied!!.name)
            assertFalse(newHighRes.exists())

            // 3) Missing replacement cover falls back to preserving old cover.
            assertTrue(shouldPreserveOldCover(oldEntry, newEntry.copy(artworkUri = null, artworkQuality = null), oldLowRes))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun diskCacheDelimitedDeleteOnlyRemovesMatchingPlaylistEntry() {
        val root = Files.createTempDirectory("sonora-cache-test").toFile()
        try {
            val cache = MusicDiskCache(root)
            cache.write("release_us:playlist:true:p.1:12345", "one", String.serializer())
            cache.write("release_us:playlist:true:p.10:12345", "ten", String.serializer())

            cache.deleteContaining(":p.1:")

            assertNull(cache.read("release_us:playlist:true:p.1:12345", String.serializer()))
            assertEquals("ten", cache.read("release_us:playlist:true:p.10:12345", String.serializer())?.value)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun planDownloadsAndCollectionDownloadsIgnoreUnsavedRegionUnavailableTracks() {
        val savedFull = Track(id = "1", title = "Saved", artist = "Artist")
        val unavailableUnsaved = Track(id = "2", title = "Blocked", artist = "Artist", regionUnavailable = true)
        val unavailableSavedNeedsLicense = Track(id = "3", title = "Legacy Offline", artist = "Artist", regionUnavailable = true)
        val playableUnsaved = Track(id = "4", title = "Playable", artist = "Artist")

        val offline = mapOf(
            savedFull.stableKey to OfflineTrack(
                track = savedFull,
                kind = OfflineKind.FULL,
                dirName = "d1",
            ),
            unavailableSavedNeedsLicense.stableKey to OfflineTrack(
                track = unavailableSavedNeedsLicense,
                kind = OfflineKind.PREVIEW,
                dirName = "d3",
            ),
        )

        val plan = planDownloads(
            tracks = listOf(savedFull, unavailableUnsaved, unavailableSavedNeedsLicense, playableUnsaved),
            saved = offline,
            active = emptyMap(),
        )
        assertEquals(setOf(unavailableSavedNeedsLicense.stableKey, playableUnsaved.stableKey), plan.queued.keys)

        val collection = collectionDownloads(
            tracks = listOf(savedFull, unavailableUnsaved),
            offline = offline,
            active = emptyMap(),
        )
        assertEquals(1, collection.total)
        assertEquals(1, collection.full)
        assertTrue(collection.allFull)
    }

    @Test
    fun adjacentPlayableSkipsRegionUnavailableTracksWithoutLooping() {
        val t0 = Track(id = "0", title = "Zero", artist = "A")
        val t1 = Track(id = "1", title = "Blocked1", artist = "A", regionUnavailable = true)
        val t2 = Track(id = "2", title = "Two", artist = "A")
        val t3 = Track(id = "3", title = "Blocked3", artist = "A", regionUnavailable = true)
        val queue = listOf(t0, t1, t2, t3)
        val canPlay: (Track) -> Boolean = { !it.regionUnavailable }

        val offAt0 = PlaybackUiState(queue = queue, index = 0, repeatMode = Player.REPEAT_MODE_OFF)
        assertEquals(2, offAt0.adjacentPlayable(1, canPlay))
        assertNull(offAt0.adjacentPlayable(-1, canPlay))

        val offAt2 = PlaybackUiState(queue = queue, index = 2, repeatMode = Player.REPEAT_MODE_OFF)
        assertNull(offAt2.adjacentPlayable(1, canPlay))
        assertEquals(0, offAt2.adjacentPlayable(-1, canPlay))

        val repeatAllAt2 = PlaybackUiState(queue = queue, index = 2, repeatMode = Player.REPEAT_MODE_ALL)
        assertEquals(0, repeatAllAt2.adjacentPlayable(1, canPlay))

        val shuffled = PlaybackUiState(
            queue = queue,
            index = 0,
            shuffle = true,
            shuffleOrder = listOf(0, 1, 3, 2),
            repeatMode = Player.REPEAT_MODE_OFF,
        )
        assertEquals(2, shuffled.adjacentPlayable(1, canPlay))

        val allUnavailable = PlaybackUiState(
            queue = listOf(t1, t3),
            index = 0,
            repeatMode = Player.REPEAT_MODE_ALL,
        )
        assertNull(allUnavailable.adjacentPlayable(1, canPlay))
        assertNull(allUnavailable.adjacentPlayable(-1, canPlay))
    }

    @Test
    fun chromeBarColorsBlendsProgressivelyFromZeroToFullDynamicTint() {
        val scheme = buildSeedColorScheme(ExpressiveSeedPalette.VIOLET, dark = true, style = DynamicColorStyle.EXPRESSIVE)
        val disabled = chromeBarColors(scheme, enabled = false, percent = 80)
        assertEquals(scheme.surfaceContainerHigh, disabled.container)
        assertNull(disabled.border)

        val zero = chromeBarColors(scheme, enabled = true, percent = 0)
        assertEquals(scheme.surfaceContainerHigh, zero.container)
        assertNull(zero.border)

        val half = chromeBarColors(scheme, enabled = true, percent = 50)
        val full = chromeBarColors(scheme, enabled = true, percent = 100)
        assertNotNull(half.border)
        assertNotNull(full.border)
        assertTrue(full.border!!.alpha > half.border!!.alpha)
        assertTrue(half.container != scheme.surfaceContainerHigh)
        assertTrue(full.container != half.container)
    }

    @Test
    fun expressiveDynamicColorStylesGenerateDistinctPalettesAndMonochromeDesaturates() {
        val expressive = buildSeedColorScheme(ExpressiveSeedPalette.CORAL, dark = true, style = DynamicColorStyle.EXPRESSIVE)
        val vibrant = buildSeedColorScheme(ExpressiveSeedPalette.CORAL, dark = true, style = DynamicColorStyle.VIBRANT)
        val mono = buildSeedColorScheme(ExpressiveSeedPalette.CORAL, dark = true, style = DynamicColorStyle.MONOCHROME)

        assertTrue(expressive.primary != mono.primary)
        assertTrue(expressive.tertiary != vibrant.tertiary)
        val monoChroma = maxOf(mono.primary.red, mono.primary.green, mono.primary.blue) -
            minOf(mono.primary.red, mono.primary.green, mono.primary.blue)
        val vibrantChroma = maxOf(vibrant.primary.red, vibrant.primary.green, vibrant.primary.blue) -
            minOf(vibrant.primary.red, vibrant.primary.green, vibrant.primary.blue)
        assertTrue("monochrome chroma ($monoChroma) should be much lower than vibrant ($vibrantChroma)", monoChroma < vibrantChroma * 0.25f)
    }

    @Test
    fun formatLastSyncedAndSongsOfflineSummaryAcrossLanguages() {
        val now = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 29, 12, 30, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val sameDay = now - 15 * 60 * 1000L
        val yesterday = now - 24 * 60 * 60 * 1000L
        val older = now - 5 * 24 * 60 * 60 * 1000L

        assertNull(EnglishStrings.formatLastSynced(null, now))
        assertNull(EnglishStrings.formatLastSynced(0L, now))
        assertTrue(EnglishStrings.formatLastSynced(sameDay, now)!!.startsWith("Synced today,"))
        assertTrue(EnglishStrings.formatLastSynced(yesterday, now)!!.startsWith("Synced yesterday,"))
        assertTrue(EnglishStrings.formatLastSynced(older, now)!!.startsWith("Synced "))

        assertTrue(RussianStrings.formatLastSynced(sameDay, now)!!.startsWith("Синхр. сегодня,"))
        assertTrue(RussianStrings.formatLastSynced(yesterday, now)!!.startsWith("Синхр. вчера,"))
        assertTrue(FrenchStrings.formatLastSynced(sameDay, now)!!.startsWith("Synchro aujourd’hui,"))
        assertTrue(KoreanStrings.formatLastSynced(sameDay, now)!!.startsWith("오늘 "))

        assertEquals("21 tracks · 5 offline", EnglishStrings.songsOfflineSummary(21, 5))
        assertEquals("21 трек · 5 офлайн", RussianStrings.songsOfflineSummary(21, 5))
        assertEquals("21 titres · 5 hors ligne", FrenchStrings.songsOfflineSummary(21, 5))
        assertEquals("21곡 · 오프라인 5", KoreanStrings.songsOfflineSummary(21, 5))
    }

    @Test
    fun allProgressBarStylesHaveLocalizedLabelsAcrossLanguages() {
        val allStrings = listOf(EnglishStrings, RussianStrings, FrenchStrings, KoreanStrings)
        assertEquals(10, PlayerProgressBarStyle.entries.size)
        for (strings in allStrings) {
            val labels = PlayerProgressBarStyle.entries.map { strings.progressBarStyleLabel(it) }
            assertTrue("every style label must be non-blank", labels.all { it.isNotBlank() })
            assertEquals("labels must be distinct per language", labels.size, labels.toSet().size)
        }
    }

    @Test
    fun backupSafeZipChildRejectsZipSlipAndUnsafePaths() {
        val root = Files.createTempDirectory("sonora-zipslip-test").toFile()
        try {
            assertNull(safeZipChild(root, "../evil.txt"))
            assertNull(safeZipChild(root, "/etc/passwd"))
            assertNull(safeZipChild(root, "offline/../../evil.txt"))
            assertNull(safeZipChild(root, "offline\\..\\evil.txt"))
            assertNull(safeZipChild(root, "C:\\Windows\\win.ini"))
            assertNull(safeZipChild(root, "offline/./track/audio.m4a"))
            assertNull(safeZipChild(root, ""))
            assertNull(safeZipChild(root, "offline/track\u0000.m4a"))

            val valid = safeZipChild(root, "offline/track_1/audio.flac")
            assertNotNull(valid)
            assertTrue(valid!!.canonicalPath.startsWith(root.canonicalPath + File.separator))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun backupArchiveRoundTripPreservesDataAndSplitsPortableVsDrmTracks() {
        val root = Files.createTempDirectory("sonora-backup-roundtrip").toFile()
        try {
            val coversDir = File(root, "playlist_covers").apply { mkdirs() }
            val coverFile = File(coversDir, "p.mix1.jpg").apply { writeBytes(byteArrayOf(11, 22, 33, 44)) }

            val cacheDir = File(root, "music_cache").apply { mkdirs() }
            val librarySnap = File(cacheDir, "library_v6_ru_123.json").apply { writeText("""{"savedAt":1,"value":{}}""") }
            val creditsDir = File(cacheDir, "credits").apply { mkdirs() }
            val creditSnap = File(creditsDir, "credits_100.json").apply { writeText("""{"savedAt":1,"value":{"trackKey":"100"}}""") }

            val offlineRoot = File(root, "offline").apply { mkdirs() }
            val portableDir = File(offlineRoot, "track_100").apply { mkdirs() }
            val portableAudio = File(portableDir, "audio.flac").apply { writeBytes(ByteArray(4096) { (it % 127).toByte() }) }
            val portableLyrics = File(portableDir, "lyrics.json").apply { writeText("""{"lines":["hello"]}""") }
            val portableCredits = File(portableDir, "credits.json").apply { writeText("""{"trackKey":"100","title":"Song A"}""") }
            val portableCover = File(portableDir, "cover_1200.jpg").apply { writeBytes(byteArrayOf(1, 2, 3, 4, 5)) }

            val drmDir = File(offlineRoot, "track_200").apply { mkdirs() }
            File(drmDir, "main.m3u8").apply { writeText("#EXTM3U\nseg0.m4s\n") }
            File(drmDir, "seg0.m4s").apply { writeBytes(ByteArray(2048) { 9 }) }
            File(drmDir, "lyrics.json").apply { writeText("""{"lines":["world"]}""") }
            File(drmDir, "cover.jpg").apply { writeBytes(byteArrayOf(6, 7, 8)) }

            val portableEntry = OfflineTrack(
                track = Track(id = "100", title = "Song A", artist = "Artist A", catalogId = "100"),
                kind = OfflineKind.FULL,
                dirName = "track_100",
                mainFile = portableAudio.name,
                mainPssh = null,
                bytes = portableAudio.length(),
                hasLyrics = true,
                artworkUri = localFileUri(portableCover, 1000L),
                artworkQuality = 1200,
            )
            val drmEntry = OfflineTrack(
                track = Track(id = "200", title = "Song B", artist = "Artist B", catalogId = "200"),
                kind = OfflineKind.FULL,
                dirName = "track_200",
                mainFile = "main.m3u8",
                mainPssh = "AAAAW3Bzc2gAAAAA",
                mainKeySetId = "device-bound-keyset-id",
                bytes = 2048L,
                hasLyrics = true,
                artworkUri = localFileUri(File(drmDir, "cover.jpg"), 1000L),
            )
            assertTrue(isPortableOfflineTrack(portableEntry))
            assertFalse(isPortableOfflineTrack(drmEntry))

            val prefsBackup = AppPrefsBackup(
                themeMode = "DARK",
                language = "RUSSIAN",
                dynamicColor = true,
                dynamicColorStyle = "VIBRANT",
                expressiveSeedPalette = "CORAL",
                chromeDynamicColorEnabled = true,
                chromeDynamicColorPercent = 75,
                preferredStorefront = "ru",
                streamingQuality = "LOSSLESS",
                downloadQuality = "HI_RES_LOSSLESS",
                pinnedPlaylistIds = listOf("p.mix1", "p.mix2"),
                recentSearches = listOf("Infected Mushroom", "Masterplan"),
                playlistPositions = mapOf("ru:playlist:true:p.mix1:123" to "14:0:100"),
            )
            val session = AppleSession(
                mediaUserToken = "test-mut-token",
                developerToken = "test-dev-token",
                storefront = "ru",
                cookieJar = "media-user-token=test-mut-token",
                canPlayCatalog = true,
                subscriptionType = "active",
                savedAt = 1798400000000L,
            )
            val overrides = PlaylistOverridesData(
                overrides = mapOf("p.mix1" to PlaylistOverride(coverUri = localFileUri(coverFile, 1L), title = "Custom Mix")),
                hiddenIds = setOf("p.hidden"),
            )

            val source = BackupExportSource(
                appVersionName = "1.12.2",
                appVersionCode = 74,
                settings = prefsBackup,
                session = session,
                playlistOverrides = overrides,
                playlistCoversDir = coversDir,
                musicCacheDir = cacheDir,
                offlineTracks = listOf(portableEntry, drmEntry),
                offlineRootDir = offlineRoot,
                createdAt = 1798450000000L,
            )

            val defaultZip = ByteArrayOutputStream()
            writeBackupArchive(defaultZip, source, BackupOptions())
            val bytes = defaultZip.toByteArray()
            assertFalse(inspectBackupStream(ByteArrayInputStream(bytes)).includesSession)
            java.util.zip.ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    assertFalse(entry.name == "session.json")
                }
            }

            val zipBuffer = ByteArrayOutputStream()
            val exportResult = writeBackupArchive(
                output = zipBuffer,
                source = source,
                options = BackupOptions(
                    includeSettings = true,
                    includePlaylists = true,
                    includeSession = true,
                    includeOfflineTracks = true,
                    includeOfflineAudio = true,
                ),
            )
            val archiveBytes = zipBuffer.toByteArray()
            assertEquals(archiveBytes.size.toLong(), exportResult.archiveBytes)

            val inspected = inspectBackupStream(ByteArrayInputStream(archiveBytes))
            assertEquals(BACKUP_SCHEMA_VERSION, inspected.schemaVersion)
            assertEquals("1.12.2", inspected.appVersionName)
            assertTrue(inspected.includesSettings)
            assertTrue(inspected.includesSession)
            assertEquals("ru", inspected.sessionStorefront)
            assertTrue(inspected.includesPlaylists)
            assertEquals(1, inspected.playlistOverrideCount)
            assertEquals(1, inspected.playlistCoverCount)
            assertEquals(2, inspected.cacheSnapshotCount)
            assertTrue(inspected.includesOfflineTracks)
            assertEquals(2, inspected.offlineTrackCount)
            assertEquals(1, inspected.portableAudioCount)
            assertTrue(inspected.portableAudioBytes >= portableAudio.length())

            val stagingDir = File(root, "staging")
            val staged = readAndStageBackupArchive(
                input = ByteArrayInputStream(archiveBytes),
                stagingDir = stagingDir,
                totalArchiveBytes = archiveBytes.size.toLong(),
            )
            assertEquals(prefsBackup, staged.settings)
            assertEquals(session, staged.session)
            assertEquals(overrides, staged.playlistOverrides)
            assertEquals(coverFile.readBytes().toList(), File(staged.stagedCoversDir, "p.mix1.jpg").readBytes().toList())
            assertEquals(librarySnap.readText(), File(staged.stagedCacheDir, librarySnap.name).readText())
            assertEquals(creditSnap.readText(), File(File(staged.stagedCacheDir, "credits"), creditSnap.name).readText())

            assertEquals(2, staged.offlineEntries.size)
            val restoredPortable = staged.offlineEntries.first { it.offlineTrack.track.id == "100" }
            assertTrue(restoredPortable.audioIncluded)
            assertEquals("cover_1200.jpg", restoredPortable.artworkFileName)
            assertNull(restoredPortable.offlineTrack.mainKeySetId)
            val stagedPortableDir = File(staged.stagedOfflineDir, restoredPortable.archiveDirName)
            assertEquals(portableAudio.readBytes().toList(), File(stagedPortableDir, "audio.flac").readBytes().toList())
            assertEquals(portableLyrics.readText(), File(stagedPortableDir, "lyrics.json").readText())
            assertEquals(portableCredits.readText(), File(stagedPortableDir, "credits.json").readText())
            assertTrue(File(stagedPortableDir, "cover_1200.jpg").isFile)

            val restoredDrm = staged.offlineEntries.first { it.offlineTrack.track.id == "200" }
            assertFalse(restoredDrm.audioIncluded)
            assertNull("Widevine keySetId must never be exported", restoredDrm.offlineTrack.mainKeySetId)
            val stagedDrmDir = File(staged.stagedOfflineDir, restoredDrm.archiveDirName)
            assertFalse("DRM audio playlist should not be copied", File(stagedDrmDir, "main.m3u8").exists())
            assertFalse("DRM audio segment should not be copied", File(stagedDrmDir, "seg0.m4s").exists())
            assertTrue("Lyrics should still be bundled", File(stagedDrmDir, "lyrics.json").isFile)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun backupImportRejectsArchiveContainingZipSlipEntry() {
        val root = Files.createTempDirectory("sonora-zipslip-archive").toFile()
        try {
            val baos = ByteArrayOutputStream()
            ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(ZipEntry("manifest.json"))
                zos.write(backupJson.encodeToString(BackupManifest(schemaVersion = BACKUP_SCHEMA_VERSION)).encodeToByteArray())
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("offline/../../escaped.txt"))
                zos.write("pwned".encodeToByteArray())
                zos.closeEntry()
            }
            val stagingDir = File(root, "staging")
            var threw = false
            try {
                readAndStageBackupArchive(ByteArrayInputStream(baos.toByteArray()), stagingDir)
            } catch (_: IOException) {
                threw = true
            }
            assertTrue("Expected IOException for Zip-Slip entry", threw)
            assertFalse(File(root, "escaped.txt").exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun backupLocalizationStringsExistAcrossAllFourLanguages() {
        val allStrings = listOf(EnglishStrings, RussianStrings, FrenchStrings, KoreanStrings)
        for (s in allStrings) {
            assertTrue(s.settingsCategoryBackup.isNotBlank())
            assertTrue(s.backupExportButton.isNotBlank())
            assertTrue(s.backupImportButton.isNotBlank())
            assertTrue(s.backupSessionPrivacyWarning.isNotBlank())
            assertTrue(s.backupExportSuccess("12.4 MB", 10, 8).isNotBlank())
            assertTrue(s.backupRestoreSummary(true, true, 2, 5, 8, 2).isNotBlank())
            assertTrue(s.backupRedownloadButton(3).isNotBlank())
        }
        assertEquals(4, allStrings.map { it.settingsCategoryBackup }.toSet().size)
    }

    @Test
    fun miniPlayerArtworkColorsMaintainsContrastAcrossIntensitiesAndThemes() {
        val palette = ArtworkColorPalette(
            base = Color(0xFF1A1026),
            primary = Color(0xFF7A2E62),
            secondary = Color(0xFF1F4C73),
            accent = Color(0xFFA8425E),
        )
        val lightScheme = lightColorScheme()
        val lightBase = ChromeBarColors(
            container = lightScheme.surfaceContainerHigh,
            content = lightScheme.onSurface,
            secondaryContent = lightScheme.onSurfaceVariant,
            border = null,
        )
        assertEquals(lightBase, miniPlayerArtworkColors(lightBase, palette, enabled = false, intensityPercent = 80))
        assertEquals(lightBase, miniPlayerArtworkColors(lightBase, palette, enabled = true, intensityPercent = 0))

        // Low tint on a light theme keeps dark readable text; high tint flips cleanly to crisp white.
        val lightLow = miniPlayerArtworkColors(lightBase, palette, enabled = true, intensityPercent = 15)
        assertEquals(lightBase.content, lightLow.content)
        assertNotNull(lightLow.border)

        val lightHigh = miniPlayerArtworkColors(lightBase, palette, enabled = true, intensityPercent = 85)
        assertEquals(Color.White, lightHigh.content)
        assertTrue(lightHigh.border!!.alpha > lightLow.border!!.alpha)

        val darkScheme = darkColorScheme()
        val darkBase = ChromeBarColors(
            container = darkScheme.surfaceContainerHigh,
            content = darkScheme.onSurface,
            secondaryContent = darkScheme.onSurfaceVariant,
            border = null,
        )
        val darkFull = miniPlayerArtworkColors(darkBase, palette, enabled = true, intensityPercent = 100)
        assertEquals(Color.White, darkFull.content)
        assertNotNull(darkFull.border)
    }

    @Test
    fun parseSongRatingsJsonHandlesFavoritesDislikesAndMalformedBodies() {
        val payload = """
            {
              "data": [
                { "id": "12345", "type": "ratings", "attributes": { "value": 1 } },
                { "id": "67890", "type": "ratings", "attributes": { "value": -1 } },
                { "id": "missing", "type": "ratings" }
              ]
            }
        """.trimIndent()
        val parsed = AppleMusicApi.parseSongRatingsJson(payload)
        assertEquals(mapOf("12345" to 1, "67890" to -1), parsed)
        assertEquals(emptyMap<String, Int>(), AppleMusicApi.parseSongRatingsJson("{}"))
        assertEquals(emptyMap<String, Int>(), AppleMusicApi.parseSongRatingsJson("not-json"))
    }

    @Test
    fun miniPlayerAndFavoriteStringsExistAcrossAllFourLanguages() {
        val allStrings = listOf(EnglishStrings, RussianStrings, FrenchStrings, KoreanStrings)
        for (s in allStrings) {
            assertTrue(s.miniPlayerArtworkBgTitle.isNotBlank())
            assertTrue(s.miniPlayerArtworkIntensityLabel.isNotBlank())
            assertTrue(s.miniPlayerAnimateBgTitle.isNotBlank())
            assertTrue(s.settingsGroupFloatingBars.isNotBlank())
            assertTrue(s.bottomBarArtworkBgTitle.isNotBlank())
            assertTrue(s.miniPlayerOutlineTitle.isNotBlank())
            assertTrue(s.miniPlayerOutlineIntensityLabel.isNotBlank())
            for (mode in ChromeBarTintMode.entries) {
                assertTrue(s.chromeBarTintModeLabel(mode).isNotBlank())
                assertTrue(s.chromeBarTintModeHint(mode).isNotBlank())
            }
            assertTrue(s.favoriteSong.isNotBlank())
            assertTrue(s.unfavoriteSong.isNotBlank())
            assertTrue(s.favoritedSongNotice("Test").isNotBlank())
            assertTrue(s.unfavoritedSongNotice("Test").isNotBlank())
        }
        assertEquals(4, allStrings.map { it.miniPlayerArtworkBgTitle }.toSet().size)
        assertEquals(4, allStrings.map { it.favoriteSong }.toSet().size)
        assertEquals(4, allStrings.map { it.miniPlayerOutlineTitle }.toSet().size)
    }

    @Test
    fun miniPlayerOutlineAndBottomBarPillAdaptAcrossModesAndStrengths() {
        val scheme = darkColorScheme()
        val palette = ArtworkColorPalette(
            base = Color(0xFF1A1026),
            primary = Color(0xFF7A2E62),
            secondary = Color(0xFF1F4C73),
            accent = Color(0xFFA8425E),
        )
        assertNull(miniPlayerOutlineBorder(false, 50, ChromeBarTintMode.DEFAULT, scheme, palette, false))
        assertNull(miniPlayerOutlineBorder(true, 0, ChromeBarTintMode.ARTWORK, scheme, palette, true))

        val subtle = miniPlayerOutlineBorder(true, 20, ChromeBarTintMode.ARTWORK, scheme, palette, true)
        val strong = miniPlayerOutlineBorder(true, 100, ChromeBarTintMode.ARTWORK, scheme, palette, true)
        assertNotNull(subtle)
        assertNotNull(strong)
        assertTrue(strong!!.first > subtle!!.first)
        assertTrue(strong.second.alpha > subtle.second.alpha)

        val defaultPill = bottomBarActivePillColors(scheme, scheme.surfaceContainerHigh, palette, artworkActive = false, intensityPercent = 80)
        assertEquals(scheme.primary to scheme.onPrimary, defaultPill)

        val artworkPill = bottomBarActivePillColors(scheme, scheme.surfaceContainerHigh, palette, artworkActive = true, intensityPercent = 80)
        assertEquals(Color.White, artworkPill.second)
        assertTrue(artworkPill.first != scheme.primary)
    }

    @Test
    fun barEffectsAndLibraryCountSummariesLocalizedAcrossFourLanguages() {
        val allStrings = listOf(EnglishStrings, RussianStrings, FrenchStrings, KoreanStrings)
        assertTrue(ChromeBarEffect.GLASS.isTranslucent)
        assertTrue(ChromeBarEffect.COSMOS.isTranslucent)
        assertFalse(ChromeBarEffect.FLUID.isTranslucent)
        assertFalse(ChromeBarEffect.DEPTH.isTranslucent)

        for (s in allStrings) {
            for (effect in ChromeBarEffect.entries) {
                assertTrue(s.chromeBarEffectLabel(effect).isNotBlank())
                assertTrue(s.chromeBarEffectHint(effect).isNotBlank())
            }
            assertTrue(s.playlistsCountSummary(4, 52).isNotBlank())
            assertTrue(s.albumsCountSummary(12, 140).isNotBlank())
            assertTrue(s.qualitySectionTranscoded.isNotBlank())
            assertTrue(s.qualitySectionOriginal.isNotBlank())
            assertTrue(s.qualitySectionOutput.isNotBlank())
        }
        assertEquals("4 playlists · 52 tracks", EnglishStrings.playlistsCountSummary(4, 52))
        assertEquals("12 albums · 140 tracks", EnglishStrings.albumsCountSummary(12, 140))
        assertEquals("4 плейлиста · 52 трека", RussianStrings.playlistsCountSummary(4, 52))
        assertEquals("12 альбомов · 140 треков", RussianStrings.albumsCountSummary(12, 140))
        assertEquals("1 альбом · 10 треков", RussianStrings.albumsCountSummary(1, 10))
    }

    @Test
    fun formatOutputRouteCapabilitiesReportsHighestEncodingAndRate() {
        assertNull(formatOutputRouteCapabilities(intArrayOf(), intArrayOf()))
        assertEquals(
            "PCM Float 32-bit · 192 kHz",
            formatOutputRouteCapabilities(
                intArrayOf(android.media.AudioFormat.ENCODING_PCM_16BIT, android.media.AudioFormat.ENCODING_PCM_FLOAT),
                intArrayOf(44100, 48000, 192000),
            ),
        )
        assertEquals(
            "PCM 16-bit · 48 kHz",
            formatOutputRouteCapabilities(
                intArrayOf(android.media.AudioFormat.ENCODING_PCM_16BIT),
                intArrayOf(48000),
            ),
        )
    }

    @Test
    fun normalizeMiniPlayerButtonsDeduplicatesCapsAndLocalizedAcrossLanguages() {
        assertEquals(DEFAULT_MINI_PLAYER_BUTTONS, normalizeMiniPlayerButtons(emptyList()))
        assertEquals(
            listOf(
                MiniPlayerButton.FAVORITE,
                MiniPlayerButton.PREVIOUS,
                MiniPlayerButton.PLAY_PAUSE,
                MiniPlayerButton.NEXT,
            ),
            normalizeMiniPlayerButtons(
                listOf(
                    MiniPlayerButton.FAVORITE,
                    MiniPlayerButton.FAVORITE,
                    MiniPlayerButton.PREVIOUS,
                    MiniPlayerButton.PLAY_PAUSE,
                    MiniPlayerButton.NEXT,
                    MiniPlayerButton.SHUFFLE,
                    MiniPlayerButton.REPEAT,
                ),
            ),
        )
        val allStrings = listOf(EnglishStrings, RussianStrings, FrenchStrings, KoreanStrings)
        for (s in allStrings) {
            assertTrue(s.miniPlayerButtonsTitle.isNotBlank())
            assertTrue(s.bottomBarOutlineTitle.isNotBlank())
            assertTrue(s.bottomBarOutlineSubtitle.isNotBlank())
            for (btn in MiniPlayerButton.entries) {
                assertTrue(s.miniPlayerButtonLabel(btn).isNotBlank())
            }
        }
    }

    @Test
    fun appNoticeBusAndBottomClearanceStayAboveFloatingChrome() {
        AppNoticeBus.clear()
        AppNoticeBus.show("   ")
        assertNull(AppNoticeBus.current.value)

        AppNoticeBus.show("Added to Favorites")
        val first = AppNoticeBus.current.value
        assertNotNull(first)
        assertEquals("Added to Favorites", first!!.message)

        AppNoticeBus.show("Download queued", long = true)
        val second = AppNoticeBus.current.value
        assertNotNull(second)
        assertTrue(second!!.id > first.id)
        assertTrue(second.durationMs > first.durationMs)

        // Dismissing a superseded notice ID must not clear the newer active notice.
        AppNoticeBus.dismiss(first.id)
        assertEquals(second.id, AppNoticeBus.current.value?.id)

        AppNoticeBus.dismiss(second.id)
        assertNull(AppNoticeBus.current.value)

        // Positioning always clears both the miniplayer and bottom navigation pill.
        val withMiniFallback = computeAppNoticeBottomPaddingDp(
            navBarBottomDp = 24f,
            hiddenByOverlay = false,
            hasNowPlaying = true,
            measuredChromeHeightDp = 0f,
        )
        assertEquals(198f, withMiniFallback, 0.01f)

        val withMeasuredTallMini = computeAppNoticeBottomPaddingDp(
            navBarBottomDp = 24f,
            hiddenByOverlay = false,
            hasNowPlaying = true,
            measuredChromeHeightDp = 196f,
        )
        assertEquals(210f, withMeasuredTallMini, 0.01f)

        val withoutMini = computeAppNoticeBottomPaddingDp(
            navBarBottomDp = 24f,
            hiddenByOverlay = false,
            hasNowPlaying = false,
            measuredChromeHeightDp = 102f,
        )
        assertEquals(118f, withoutMini, 0.01f)

        val overlayOpen = computeAppNoticeBottomPaddingDp(
            navBarBottomDp = 24f,
            hiddenByOverlay = true,
            hasNowPlaying = true,
            measuredChromeHeightDp = 196f,
        )
        assertEquals(48f, overlayOpen, 0.01f)

        val keyboardOpenOverlay = computeAppNoticeBottomPaddingDp(
            navBarBottomDp = 24f,
            hiddenByOverlay = true,
            hasNowPlaying = false,
            measuredChromeHeightDp = 0f,
            imeBottomDp = 280f,
        )
        assertEquals(296f, keyboardOpenOverlay, 0.01f)

        val keyboardOpenTabs = computeAppNoticeBottomPaddingDp(
            navBarBottomDp = 24f,
            hiddenByOverlay = false,
            hasNowPlaying = true,
            measuredChromeHeightDp = 160f,
            imeBottomDp = 300f,
        )
        assertEquals(316f, keyboardOpenTabs, 0.01f)
    }

    @Test
    fun auditFixesPreserveConcurrentFavoritesPcmLabelsAndGlassContrast() {
        // Rolling back failed Track A must not clobber Track B's concurrent favorite.
        val afterConcurrentWrites = setOf("track-a", "track-b")
        assertEquals(setOf("track-b"), applyFavoriteRollback(afterConcurrentWrites, "track-a", wasFavorited = false))
        assertEquals(setOf("track-a", "track-b"), applyFavoriteRollback(setOf("track-b"), "track-a", wasFavorited = true))

        // AudioTrack PCM encoding labels cover 16/24/32-bit and Float PCM cleanly.
        assertEquals("PCM 16-bit", formatAudioTrackEncoding(C.ENCODING_PCM_16BIT, "Unknown"))
        assertEquals("PCM 24-bit", formatAudioTrackEncoding(C.ENCODING_PCM_24BIT, "Unknown"))
        assertEquals("PCM 24-bit", formatAudioTrackEncoding(C.ENCODING_PCM_24BIT_BIG_ENDIAN, "Unknown"))
        assertEquals("PCM 32-bit", formatAudioTrackEncoding(C.ENCODING_PCM_32BIT, "Unknown"))
        assertEquals("PCM 32-bit", formatAudioTrackEncoding(C.ENCODING_PCM_32BIT_BIG_ENDIAN, "Unknown"))
        assertEquals("PCM Float 32-bit", formatAudioTrackEncoding(C.ENCODING_PCM_FLOAT, "Unknown"))
        assertEquals("Unknown", formatAudioTrackEncoding(C.ENCODING_INVALID, "Unknown"))

        // Light-theme Glass keeps crisp dark text when translucent glass surface remains light,
        // while Cosmos dark wash switches cleanly to white text.
        val lightBase = ChromeBarColors(
            container = Color(0xFFF2ECE6),
            content = Color(0xFF1D1B1A),
            secondaryContent = Color(0xFF4F4945),
        )
        val palette = ArtworkColorPalette(
            base = Color(0xFF241630),
            primary = Color(0xFF7A2E62),
            secondary = Color(0xFF1F4C73),
            accent = Color(0xFFA8425E),
        )
        val lightGlass = miniPlayerArtworkColors(
            base = lightBase,
            palette = palette,
            enabled = true,
            intensityPercent = 70,
            effect = ChromeBarEffect.GLASS,
        )
        assertEquals(lightBase.content, lightGlass.content)

        val lightCosmos = miniPlayerArtworkColors(
            base = lightBase,
            palette = palette,
            enabled = true,
            intensityPercent = 70,
            effect = ChromeBarEffect.COSMOS,
        )
        assertEquals(Color.White, lightCosmos.content)
    }

    @Test
    fun artistResolutionCandidatesAndInstallerErrorReportingWorkCleanly() {
        assertEquals(emptyList<String>(), extractArtistSearchCandidates(""))
        assertEquals(emptyList<String>(), extractArtistSearchCandidates("Unknown Artist"))
        assertEquals(
            listOf("Lorien Testard, Alice Duport-Percier", "Lorien Testard", "Alice Duport-Percier"),
            extractArtistSearchCandidates("Lorien Testard, Alice Duport-Percier"),
        )
        assertEquals(
            listOf("Daft Punk", "Daft Punk (feat. Pharrell Williams)"),
            extractArtistSearchCandidates("Daft Punk (feat. Pharrell Williams)"),
        )
        assertEquals(
            listOf("Hans Zimmer & Lisa Gerrard", "Hans Zimmer", "Lisa Gerrard"),
            extractArtistSearchCandidates("Hans Zimmer & Lisa Gerrard"),
        )

        val allStrings = listOf(EnglishStrings, RussianStrings, FrenchStrings, KoreanStrings)
        for (s in allStrings) {
            assertTrue(s.goToArtist.isNotBlank())
            assertTrue(s.chooseArtistTitle.isNotBlank())
            assertTrue(s.artistNotFoundNotice.isNotBlank())
        }

        val release = AppReleaseInfo(
            tagName = "v1.13.1",
            version = "1.13.1",
            title = "v1.13.1",
            notes = "",
            htmlUrl = "https://github.com/PatheticNeatness/Sonora/releases/tag/v1.13.1",
            apkUrl = null,
            apkName = null,
            apkSizeBytes = 0L,
            publishedAt = "",
            digest = null,
        )
        val installing = UpdateState.Installing(release = release, sessionId = 42)
        val conflict = installing.afterStatus(
            status = PackageInstaller.STATUS_FAILURE_CONFLICT,
            confirmation = null,
            statusMessage = "INSTALL_FAILED_UPDATE_INCOMPATIBLE",
        ) as UpdateState.Error
        assertTrue(conflict.message.contains("Signing certificate conflict"))
        assertTrue(conflict.message.contains("Backup & Restore"))

        val otherError = installing.afterStatus(
            status = PackageInstaller.STATUS_FAILURE_STORAGE,
            confirmation = null,
            statusMessage = "Insufficient storage",
        ) as UpdateState.Error
        assertTrue(otherError.message.contains("Insufficient storage"))
    }

    @Test
    fun usbMixerCandidateSelectionAndHardwareCodecFormattingWorkCleanly() {
        val candidates = listOf(
            MixerCandidate(android.media.AudioFormat.ENCODING_PCM_16BIT, 48_000, bitPerfect = false),
            MixerCandidate(android.media.AudioFormat.ENCODING_PCM_24BIT_PACKED, 96_000, bitPerfect = true),
            MixerCandidate(android.media.AudioFormat.ENCODING_PCM_FLOAT, 96_000, bitPerfect = false),
            MixerCandidate(android.media.AudioFormat.ENCODING_PCM_32BIT, 192_000, bitPerfect = false),
        )
        // Effects OFF -> picks exact 96 kHz Bit-Perfect USB mode
        val bp96 = selectPreferredMixerCandidate(candidates, desiredSampleRate = 96_000, bitPerfectAllowed = true)
        assertEquals(MixerCandidate(android.media.AudioFormat.ENCODING_PCM_24BIT_PACKED, 96_000, bitPerfect = true), bp96)

        // Effects ON -> skips Bit-Perfect and picks 96 kHz Float 32-bit mixed mode (no downsampling!)
        val dsp96 = selectPreferredMixerCandidate(candidates, desiredSampleRate = 96_000, bitPerfectAllowed = false)
        assertEquals(MixerCandidate(android.media.AudioFormat.ENCODING_PCM_FLOAT, 96_000, bitPerfect = false), dsp96)

        // 44.1 kHz track when DAC has 48 kHz & 88.2 kHz -> prefers exact integer multiple 88.2 kHz
        val integerCandidates = listOf(
            MixerCandidate(android.media.AudioFormat.ENCODING_PCM_24BIT_PACKED, 48_000, bitPerfect = false),
            MixerCandidate(android.media.AudioFormat.ENCODING_PCM_24BIT_PACKED, 88_200, bitPerfect = false),
        )
        val picked44 = selectPreferredMixerCandidate(integerCandidates, desiredSampleRate = 44_100, bitPerfectAllowed = false)
        assertEquals(88_200, picked44?.sampleRate)

        // Supported hardware codecs formatting for USB DAC, Bluetooth A2DP, LE Audio, and HDMI eARC
        val usbCodecs = formatSupportedHardwareCodecs(
            encodings = intArrayOf(
                android.media.AudioFormat.ENCODING_PCM_16BIT,
                android.media.AudioFormat.ENCODING_PCM_24BIT_PACKED,
                android.media.AudioFormat.ENCODING_PCM_32BIT,
                android.media.AudioFormat.ENCODING_PCM_FLOAT,
                android.media.AudioFormat.ENCODING_DSD,
            ),
        )
        assertEquals("PCM 16/24/32-bit, Float 32-bit · DSD", usbCodecs)

        val btCodecs = formatSupportedHardwareCodecs(
            encodings = intArrayOf(android.media.AudioFormat.ENCODING_PCM_16BIT),
            isBluetoothA2dp = true,
            bluetoothA2dpNote = EnglishStrings.outputBluetoothCodecsSystemNote,
        )
        assertEquals("PCM 16-bit · A2DP (LDAC / LHDC / aptX / AAC — system)", btCodecs)

        val bleCodecs = formatSupportedHardwareCodecs(
            encodings = intArrayOf(android.media.AudioFormat.ENCODING_PCM_16BIT, android.media.AudioFormat.ENCODING_PCM_24BIT_PACKED),
            isBleAudio = true,
        )
        assertEquals("LC3 (LE Audio) · PCM 16/24-bit", bleCodecs)

        val hdmiCodecs = formatSupportedHardwareCodecs(
            encodings = intArrayOf(
                android.media.AudioFormat.ENCODING_PCM_16BIT,
                android.media.AudioFormat.ENCODING_E_AC3_JOC,
                android.media.AudioFormat.ENCODING_DOLBY_TRUEHD,
                android.media.AudioFormat.ENCODING_DTS_HD_MA,
            ),
        )
        assertEquals("PCM 16-bit · Dolby TrueHD · Dolby Atmos · DTS-HD MA", hdmiCodecs)

        val hwCaps = formatHardwareCapabilitiesSummary(
            sampleRates = intArrayOf(44_100, 48_000, 96_000, 192_000),
            channelCounts = intArrayOf(2),
            strings = EnglishStrings,
            bitPerfectCapable = true,
            spatialAudioActive = false,
        )
        assertEquals("44.1 kHz – 192 kHz · Stereo · Bit-Perfect", hwCaps)

        // Android Bluetooth A2DP virtual 16-bit / 48 kHz placeholder detection
        assertTrue(
            isBluetoothA2dpPlaceholder(
                intArrayOf(android.media.AudioFormat.ENCODING_PCM_16BIT),
                intArrayOf(48_000),
            ),
        )
        assertTrue(isBluetoothA2dpPlaceholder(intArrayOf(), intArrayOf()))
        assertFalse(
            isBluetoothA2dpPlaceholder(
                intArrayOf(android.media.AudioFormat.ENCODING_PCM_16BIT, android.media.AudioFormat.ENCODING_PCM_24BIT_PACKED),
                intArrayOf(48_000),
            ),
        )
        assertFalse(
            isBluetoothA2dpPlaceholder(
                intArrayOf(android.media.AudioFormat.ENCODING_PCM_16BIT),
                intArrayOf(48_000, 96_000),
            ),
        )
        assertEquals(
            "Stereo",
            formatHardwareCapabilitiesSummary(
                sampleRates = intArrayOf(),
                channelCounts = intArrayOf(2),
                strings = EnglishStrings,
            ),
        )

        val allStrings = listOf(EnglishStrings, RussianStrings, FrenchStrings, KoreanStrings)
        for (s in allStrings) {
            assertTrue(s.outputBluetoothHalSuffix.isNotBlank())
            assertTrue(s.outputBluetoothCodecsSystemNote.isNotBlank())
            assertTrue(s.outputBluetoothManagedBySystem.isNotBlank())
            assertTrue(s.outputBluetoothDisclaimer.isNotBlank())
            assertTrue(s.openBluetoothSettings.isNotBlank())
            assertTrue(s.qualitySupportedCodecsLabel.isNotBlank())
            assertTrue(s.qualityHardwareCapsLabel.isNotBlank())
            assertTrue(s.outputDeviceUsbHeadset.isNotBlank())
            assertTrue(s.outputDeviceWiredHeadset.isNotBlank())
            assertTrue(s.outputSpatialAudioBadge.isNotBlank())
            assertTrue(s.allSongs.isNotBlank())
            assertTrue(s.showMoreTopTracks(20).contains("20"))
            assertTrue(s.showLess.isNotBlank())
            assertTrue(s.aboutArtistTitle.isNotBlank())
            assertTrue(s.readMore.isNotBlank())
            assertTrue(s.loadMoreSongs.isNotBlank())
            assertTrue(s.artistOriginLabel.isNotBlank())
            assertTrue(s.artistFormedLabel.isNotBlank())
            assertTrue(s.albumsLayoutToggleLabel(true).isNotBlank())
            assertTrue(s.albumsLayoutToggleLabel(false).isNotBlank())
        }

        assertEquals(
            "Muse formed in Teignmouth & won awards.\n\nNew album — \"Will of the People\".",
            cleanAppleBio("<p>Muse formed in <i>Teignmouth</i> &amp; won awards.</p><p>New album &mdash; &quot;Will of the People&quot;.</p>"),
        )
        assertEquals("", cleanAppleBio("   "))
    }
}
