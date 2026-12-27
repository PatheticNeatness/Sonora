package com.sonora.music

import com.sonora.music.core.Album
import com.sonora.music.core.Playlist
import com.sonora.music.core.ReleaseDetail
import com.sonora.music.core.Track
import com.sonora.music.data.HomeData
import com.sonora.music.data.LibraryData
import com.sonora.music.data.reconcileHome
import com.sonora.music.data.reconcileLibrary
import com.sonora.music.data.reconcileReleaseDetail
import com.sonora.music.data.sameArtworkUrl
import com.sonora.music.data.sameHomeForUi
import com.sonora.music.data.sameLibraryForUi
import com.sonora.music.data.sameReleaseForUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RefreshMergeTest {
    private val appleArtA = "https://is1-ssl.mzstatic.com/image/thumb/Music124/v4/c6/b7/27/cover.jpg/{w}x{h}bb.jpg"
    private val appleArtSimilar = "https://is2-ssl.mzstatic.com/image/thumb/Music124/v4/c6/b7/27/cover.jpg/600x600bb.jpg?l=en-US"
    private val appleArtChanged = "https://is1-ssl.mzstatic.com/image/thumb/Music124/v4/aa/bb/cc/other.jpg/{w}x{h}bb.jpg"

    private fun track(
        id: String = "track-1",
        artwork: String? = appleArtA,
        preview: String = "https://audio.example/preview.m4a",
    ) = Track(
        id = id,
        title = "Song",
        artist = "Artist",
        album = "Album",
        artworkUrl = artwork,
        previewUrl = preview,
        enhancedHls = "https://play.example/track.m3u8",
    )

    @Test
    fun appleArtworkVariantsShareIdentityButChangedAssetDoesNot() {
        assertTrue(sameArtworkUrl(appleArtA, appleArtSimilar))
        assertFalse(sameArtworkUrl(appleArtA, appleArtChanged))
        assertFalse(sameArtworkUrl(null, appleArtA))
    }

    @Test
    fun localArtworkVersionBusterIsNotTreatedAsSimilar() {
        val oldCover = "file:///data/user/0/com.sonora.music/files/offline/1/cover.jpg?v=1"
        val newCover = "file:///data/user/0/com.sonora.music/files/offline/1/cover.jpg?v=2"
        assertFalse(sameArtworkUrl(oldCover, newCover))
        assertTrue(sameArtworkUrl(oldCover, oldCover))
    }

    @Test
    fun homeRefreshKeepsExistingArtworkForSimilarUrlsAndSkipsUiUpdate() {
        val old = HomeData("us", listOf(track()), emptyList(), emptyList())
        val fresh = HomeData(
            "us",
            listOf(track(artwork = appleArtSimilar, preview = "https://audio.example/preview-2.m4a")),
            emptyList(),
            emptyList(),
        )

        val reconciled = reconcileHome(old, fresh)

        assertEquals(appleArtA, reconciled.topSongs.single().artworkUrl)
        assertTrue(sameHomeForUi(old, reconciled))
    }

    @Test
    fun homeRefreshReportsRealArtworkOrMetadataChange() {
        val oldTrack = track()
        val old = HomeData("us", listOf(oldTrack), emptyList(), emptyList())

        val newArtReconciled = reconcileHome(
            old,
            HomeData("us", listOf(track(artwork = appleArtChanged)), emptyList(), emptyList()),
        )
        assertEquals(appleArtChanged, newArtReconciled.topSongs.single().artworkUrl)
        assertFalse(sameHomeForUi(old, newArtReconciled))

        val renamed = reconcileHome(
            old,
            HomeData("us", listOf(oldTrack.copy(title = "Renamed")), emptyList(), emptyList()),
        )
        assertFalse(sameHomeForUi(old, renamed))
    }

    @Test
    fun libraryRefreshReusesArtworkAndDetectsPlaylistChanges() {
        val oldPlaylist = Playlist(id = "pl-1", title = "Mix", artworkUrl = appleArtA)
        val old = LibraryData(playlists = listOf(oldPlaylist), songs = listOf(track()))
        val fresh = LibraryData(
            playlists = listOf(Playlist(id = "pl-1", title = "Mix", artworkUrl = appleArtSimilar)),
            songs = listOf(track(preview = "https://audio.example/preview-2.m4a")),
        )

        val reconciled = reconcileLibrary(old, fresh)
        assertEquals(appleArtA, reconciled.playlists.single().artworkUrl)
        assertTrue(sameLibraryForUi(old, reconciled))

        val renamed = reconcileLibrary(
            old,
            fresh.copy(playlists = listOf(oldPlaylist.copy(title = "Mix 2"))),
        )
        assertFalse(sameLibraryForUi(old, renamed))
        assertEquals("Mix 2", renamed.playlists.single().title)
    }

    @Test
    fun releaseRefreshKeepsSimilarArtworkAndIgnoresVolatilePlaybackUrls() {
        val old = ReleaseDetail(
            id = "album-1",
            title = "Album",
            artist = "Artist",
            artworkUrl = appleArtA,
            tracks = listOf(track()),
        )
        val fresh = old.copy(
            artworkUrl = appleArtSimilar,
            tracks = listOf(track(preview = "https://audio.example/preview-3.m4a")),
        )

        val reconciled = reconcileReleaseDetail(old, fresh)
        assertEquals(appleArtA, reconciled.artworkUrl)
        assertTrue(sameReleaseForUi(old, reconciled))

        val realChange = reconcileReleaseDetail(
            old,
            fresh.copy(artworkUrl = appleArtChanged),
        )
        assertEquals(appleArtChanged, realChange.artworkUrl)
        assertFalse(sameReleaseForUi(old, realChange))
    }
}
