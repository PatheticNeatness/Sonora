package com.sonora.music

import androidx.compose.material3.darkColorScheme
import androidx.media3.common.Player
import com.sonora.music.api.AppleAttributes
import com.sonora.music.api.AppleResource
import com.sonora.music.core.Album
import com.sonora.music.core.DynamicColorStyle
import com.sonora.music.core.ExpressiveSeedPalette
import com.sonora.music.core.OfflineKind
import com.sonora.music.core.OfflineTrack
import com.sonora.music.core.PlayerProgressBarStyle
import com.sonora.music.core.Playlist
import com.sonora.music.core.PlaylistSortOption
import com.sonora.music.core.Track
import com.sonora.music.core.artworkAt
import com.sonora.music.data.LibraryData
import com.sonora.music.data.MusicDiskCache
import com.sonora.music.data.reconcileLibrary
import com.sonora.music.data.toPlaylist
import com.sonora.music.download.planDownloads
import com.sonora.music.download.preserveExtras
import com.sonora.music.download.shouldPreserveOldCover
import com.sonora.music.playback.PlaybackUiState
import com.sonora.music.ui.EnglishStrings
import com.sonora.music.ui.FrenchStrings
import com.sonora.music.ui.KoreanStrings
import com.sonora.music.ui.RussianStrings
import com.sonora.music.ui.buildRecentLibraryItems
import com.sonora.music.ui.buildSeedColorScheme
import com.sonora.music.ui.chromeBarColors
import com.sonora.music.ui.collectionDownloads
import com.sonora.music.ui.sortPlaylistsWithPinned
import kotlinx.serialization.builtins.serializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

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
}
