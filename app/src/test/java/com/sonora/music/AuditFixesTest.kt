package com.sonora.music

import com.sonora.music.api.AppleAttributes
import com.sonora.music.api.AppleResource
import com.sonora.music.core.Album
import com.sonora.music.core.Playlist
import com.sonora.music.core.PlaylistSortOption
import com.sonora.music.core.artworkAt
import com.sonora.music.data.LibraryData
import com.sonora.music.data.reconcileLibrary
import com.sonora.music.data.toPlaylist
import com.sonora.music.ui.EnglishStrings
import com.sonora.music.ui.FrenchStrings
import com.sonora.music.ui.KoreanStrings
import com.sonora.music.ui.RussianStrings
import com.sonora.music.ui.buildRecentLibraryItems
import com.sonora.music.ui.sortPlaylistsWithPinned
import org.junit.Assert.assertEquals
import org.junit.Test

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
}
