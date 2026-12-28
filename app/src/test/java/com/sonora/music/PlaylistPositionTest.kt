package com.sonora.music

import com.sonora.music.core.*
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistPositionTest {
    private val tracks = (1..5).map { Track("$it", "Song $it", "Artist") }
    private val saved = PlaylistPosition(1, 47, "2")

    @Test fun defaultFollowsPlaybackWithOneRowOfContext() {
        assertEquals(PlaylistStart.PLAYING, AppSettings().playlistStart)
        val librarySong = Track("i.abc", "Song", "Artist", catalogId = "4")
        assertEquals(4 to 0, playlistStartPosition(PlaylistStart.PLAYING, tracks, 2, librarySong, saved))
    }

    @Test fun beginningIgnoresPlaybackAndHistory() {
        assertEquals(0 to 0, playlistStartPosition(PlaylistStart.BEGINNING, tracks, 2, tracks.last(), saved))
    }

    @Test fun lastPositionFollowsSongAcrossSortingAndBannerChanges() {
        assertEquals(6 to 47, playlistStartPosition(PlaylistStart.LAST_POSITION, tracks.reversed(), 3, tracks.last(), saved))
    }

    @Test fun removedSongFallsBackToNearestRemainingRow() {
        assertEquals(2 to 47, saved.resolve(tracks.take(1), 2))
        assertEquals(0 to 0, saved.resolve(emptyList(), 2))
    }

    @Test fun headerOffsetSurvivesExtraBanner() {
        assertEquals(2 to 20, PlaylistPosition(-1, 20, null).resolve(tracks, 3))
    }

    @Test fun missingHistoryOrAbsentPlayingSongStartsAtTop() {
        assertEquals(0 to 0, playlistStartPosition(PlaylistStart.LAST_POSITION, tracks, 2, tracks.last(), null))
        assertEquals(0 to 0, playlistStartPosition(PlaylistStart.PLAYING, tracks, 2, null, saved))
        assertEquals(0 to 0, playlistStartPosition(PlaylistStart.PLAYING, tracks, 2, tracks.last().copy(id = "9"), saved))
    }
}
