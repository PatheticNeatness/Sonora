package com.sonora.music

import com.sonora.music.api.AppleAttributes
import com.sonora.music.api.AppleResource
import com.sonora.music.core.Album
import com.sonora.music.core.OfflineKind
import com.sonora.music.core.OfflineTrack
import com.sonora.music.core.Playlist
import com.sonora.music.core.PlaylistSortOption
import com.sonora.music.core.Track
import com.sonora.music.core.artworkAt
import com.sonora.music.data.LibraryData
import com.sonora.music.data.MusicDiskCache
import com.sonora.music.data.reconcileLibrary
import com.sonora.music.data.toPlaylist
import com.sonora.music.download.preserveExtras
import com.sonora.music.download.shouldPreserveOldCover
import com.sonora.music.ui.EnglishStrings
import com.sonora.music.ui.FrenchStrings
import com.sonora.music.ui.KoreanStrings
import com.sonora.music.ui.RussianStrings
import com.sonora.music.ui.buildRecentLibraryItems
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
}
