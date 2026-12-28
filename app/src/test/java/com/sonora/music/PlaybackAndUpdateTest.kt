package com.sonora.music

import androidx.media3.common.Player
import com.sonora.music.core.Track
import com.sonora.music.playback.NowPlaying
import com.sonora.music.playback.PlaybackUiState
import com.sonora.music.ui.EnglishStrings
import com.sonora.music.ui.friendlyLoadMessage
import com.sonora.music.update.UpdateChecker
import org.junit.Assert.*
import org.junit.Test
import java.net.UnknownHostException

class PlaybackAndUpdateTest {
    private val queue = List(8) { Track(it.toString(), "Track", "Artist") }

    @Test fun shufflePlaysEachPositionOnceAndMatchesUpNext() {
        var state = PlaybackUiState(queue = queue, index = 3).withShuffle(true)
        val upcoming = state.upcoming(20)
        assertEquals(queue.indices.toSet(), (upcoming + state.index).toSet())
        assertEquals(7, upcoming.size)
        assertFalse(state.hasPrevious)
        for (next in upcoming) {
            assertEquals(next, state.nextIndex)
            val previous = state.index
            state = state.copy(index = next)
            assertEquals(previous, state.previousIndex)
        }
        assertFalse(state.hasNext)
        assertTrue(state.upcoming(20).isEmpty())
        assertEquals(3, state.copy(repeatMode = Player.REPEAT_MODE_ALL).nextIndex)
    }

    @Test fun shuffleHandlesDuplicatesAndRestoresOriginalOrder() {
        val pair = listOf(queue.first(), queue.first())
        val shuffled = PlaybackUiState(queue = pair, index = 1).withShuffle(true)
        assertEquals(0, shuffled.nextIndex)
        assertFalse(shuffled.copy(index = 0).hasNext)
        val normal = shuffled.withShuffle(false)
        assertEquals(1, normal.index)
        assertEquals(0, normal.previousIndex)
        assertFalse(normal.hasNext)
    }

    @Test fun previousIsAvailableForRestartAfterThreeSeconds() {
        val state = PlaybackUiState(queue = queue, index = 0, nowPlaying = NowPlaying(queue.first(), "Offline"))
        assertFalse(state.copy(positionMs = 3000).hasPrevious)
        assertTrue(state.copy(positionMs = 4000).hasPrevious)
        assertTrue(state.copy(index = 1).hasPrevious)
        assertFalse(PlaybackUiState().hasPrevious)
    }

    @Test fun offlineLoadFailureProducesLocalizedRetryMessage() {
        val message = friendlyLoadMessage(UnknownHostException("android_getaddrinfo failed"), "failed", EnglishStrings)
        assertEquals(EnglishStrings.noInternet, message)
        assertTrue(message.isNotBlank())
    }

    @Test fun numericPrereleaseIdentifiersCompareByValue() {
        assertTrue(UpdateChecker.isNewerVersion("v1.9.0-rc.10", "1.9.0-rc.2"))
        assertFalse(UpdateChecker.isNewerVersion("1.9.0-rc.2", "1.9.0-rc.10"))
        assertTrue(UpdateChecker.isNewerVersion("1.9.0-rc.a", "1.9.0-rc.100"))
        assertTrue(UpdateChecker.isNewerVersion("1.9.0-rc.1", "1.9.0-rc"))
        assertTrue(UpdateChecker.isNewerVersion("1.9.0", "1.9.0-rc.10"))
        assertFalse(UpdateChecker.isNewerVersion("1.9.0+build.2", "1.9.0+build.1"))
    }
}
