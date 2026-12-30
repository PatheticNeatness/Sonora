package com.sonora.music

import com.sonora.music.core.OfflineKind
import com.sonora.music.core.OfflineTrack
import com.sonora.music.core.SongDownloadFilter
import com.sonora.music.core.Track
import com.sonora.music.core.downloadIndex
import com.sonora.music.ui.filterLibrarySongs
import com.sonora.music.ui.nextNowPlayingDismissOffset
import com.sonora.music.ui.shouldDismissNowPlaying
import com.sonora.music.ui.softGlideDurationMs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UiNavigationAndGestureTest {

    @Test
    fun softGlideDurationClampsSensiblyAcrossDistances() {
        assertEquals(130, softGlideDurationMs(remainingPx = 0f, glidePx = 420f))
        assertEquals(130, softGlideDurationMs(remainingPx = 50f, glidePx = 420f))
        assertEquals(210, softGlideDurationMs(remainingPx = 420f, glidePx = 420f))
        assertEquals(230, softGlideDurationMs(remainingPx = 900f, glidePx = 420f))
        assertEquals(130, softGlideDurationMs(remainingPx = 200f, glidePx = 0f))
    }

    @Test
    fun filterLibrarySongsCombinesDownloadFilterAndMultiTermSearch() {
        val t1 = Track(id = "1", title = "Sail On", artist = "Masterplan", album = "Masterplan")
        val t2 = Track(id = "2", title = "Spirit Never Die", artist = "Masterplan", album = "Masterplan")
        val t3 = Track(id = "3", title = "Starlight", artist = "Muse", album = "Black Holes")
        val offline = listOf(
            OfflineTrack(
                dirName = "d1",
                track = t1,
                mainFile = "/tmp/1.flac",
                kind = OfflineKind.FULL,
            ),
            OfflineTrack(
                dirName = "d3",
                track = t3,
                mainFile = "/tmp/3.flac",
                kind = OfflineKind.FULL,
            ),
        ).downloadIndex()

        val all = listOf(t1, t2, t3)
        assertEquals(listOf(t1, t3), filterLibrarySongs(all, "", SongDownloadFilter.DOWNLOADED, offline))
        assertEquals(listOf(t2), filterLibrarySongs(all, "", SongDownloadFilter.NOT_DOWNLOADED, offline))
        assertEquals(listOf(t1), filterLibrarySongs(all, "master sail", SongDownloadFilter.DOWNLOADED, offline))
        assertEquals(listOf(t2), filterLibrarySongs(all, "master", SongDownloadFilter.NOT_DOWNLOADED, offline))
        assertEquals(listOf(t3), filterLibrarySongs(all, "black muse", SongDownloadFilter.ALL, offline))
    }

    @Test
    fun nextNowPlayingDismissOffsetIgnoresNonUserSideEffectsAndClampsUserInput() {
        // SideEffect fling decay must never drift the fullscreen player downward or upward.
        assertEquals(
            0f,
            nextNowPlayingDismissOffset(currentOffsetPx = 0f, deltaY = 48f, maxOffsetPx = 1200f, isUserInput = false),
            0.001f,
        )
        assertEquals(
            180f,
            nextNowPlayingDismissOffset(currentOffsetPx = 180f, deltaY = 35f, maxOffsetPx = 1200f, isUserInput = false),
            0.001f,
        )
        // Direct user drags clamp cleanly between 0 and maxOffsetPx.
        assertEquals(
            120f,
            nextNowPlayingDismissOffset(currentOffsetPx = 80f, deltaY = 40f, maxOffsetPx = 1200f, isUserInput = true),
            0.001f,
        )
        assertEquals(
            0f,
            nextNowPlayingDismissOffset(currentOffsetPx = 50f, deltaY = -120f, maxOffsetPx = 1200f, isUserInput = true),
            0.001f,
        )
        assertEquals(
            1200f,
            nextNowPlayingDismissOffset(currentOffsetPx = 1150f, deltaY = 200f, maxOffsetPx = 1200f, isUserInput = true),
            0.001f,
        )
    }

    @Test
    fun shouldDismissNowPlayingHandlesSlowDragsFlingsAndUpwardCancel() {
        val threshold = 330f
        val fling = 2100f

        // Slow partial drag below threshold snaps back open.
        assertFalse(shouldDismissNowPlaying(offsetPx = 180f, velocityY = 120f, thresholdPx = threshold, flingVelocityPx = fling))
        // Slow drag past threshold dismisses even with zero release velocity.
        assertTrue(shouldDismissNowPlaying(offsetPx = 340f, velocityY = 0f, thresholdPx = threshold, flingVelocityPx = fling))
        // Fast downward fling dismisses even before crossing distance threshold.
        assertTrue(shouldDismissNowPlaying(offsetPx = 80f, velocityY = 2400f, thresholdPx = threshold, flingVelocityPx = fling))
        // Strong upward flick cancels minimize even if offset had crossed threshold.
        assertFalse(shouldDismissNowPlaying(offsetPx = 420f, velocityY = -2200f, thresholdPx = threshold, flingVelocityPx = fling))
    }
}
