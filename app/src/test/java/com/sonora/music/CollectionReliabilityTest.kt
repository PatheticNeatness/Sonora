package com.sonora.music

import com.sonora.music.api.AppleApiException
import com.sonora.music.api.ApplePageMeta
import com.sonora.music.api.AppleRelationships
import com.sonora.music.api.AppleResource
import com.sonora.music.api.AppleResourceListResponse
import com.sonora.music.api.AppleTrackRelationship
import com.sonora.music.api.collectPages
import com.sonora.music.api.trackPage
import com.sonora.music.core.Playlist
import com.sonora.music.core.Track
import com.sonora.music.data.applyPlaylistChange
import com.sonora.music.data.findContainingPlaylist
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class CollectionReliabilityTest {
    private val songs = List(1200) { AppleResource(id = it.toString()) }
    private val playlists = List(16) { Playlist(it.toString(), "Playlist $it") }
    private val track = Track("i.saved", "Song", "Artist", libraryId = "i.saved")

    @Test fun failedSecondPageNeverPublishesPartialSnapshot() = runBlocking {
        for (error in listOf(IOException(), CancellationException(), AppleApiException(404, "missing"))) {
            for (relationship in listOf(true, false)) {
                val old = songs.take(180)
                var cache = old
                val first = AppleResourceListResponse(songs.take(100), "next", ApplePageMeta(180))
                val failure = runCatching {
                    cache = collectPages(first, 100, relationship = relationship) { throw error }
                }.exceptionOrNull()
                assertSame(error, failure)
                assertSame(old, cache)
            }
        }
    }

    @Test fun emptyAdvertisedPageIsAnError() = runBlocking {
        val first = AppleResourceListResponse(songs.take(2), next = "more")
        val failure = runCatching { collectPages(first, 100) { AppleResourceListResponse() } }
        assertTrue(failure.exceptionOrNull() is IOException)
    }

    @Test fun relationshipCanEndAtAnExactBoundaryWithoutTotal() = runBlocking {
        val first = AppleResourceListResponse(songs.take(100))
        val result = collectPages(first, 100, relationship = true) { throw AppleApiException(404, "end") }
        assertEquals(first.data, result)
    }

    @Test fun libraryAndPlaylistsCanExceedOneThousandTracks() = runBlocking {
        for (relationship in listOf(false, true)) {
            val first = AppleResourceListResponse(songs.take(100), meta = ApplePageMeta(1200))
            val result = collectPages(first, 100, relationship = relationship) { offset ->
                assertTrue(offset < songs.size)
                AppleResourceListResponse(songs.subList(offset, offset + 100))
            }
            assertEquals(songs, result)
        }
    }

    @Test fun albumFollowsShortEmbeddedPageAndLaterNextLinks() = runBlocking {
        val album = AppleResource(relationships = AppleRelationships(
            tracks = AppleTrackRelationship(songs.take(2), next = "more"),
        ))
        val result = collectPages(album.trackPage(), 100, relationship = true) { offset ->
            val end = minOf(offset + 100, 145)
            AppleResourceListResponse(songs.subList(offset, end), if (end < 145) "more" else "")
        }
        assertEquals(songs.take(145), result)
    }

    @Test fun homeSampleStillRequiresOnlyOneRequest() = runBlocking {
        val first = AppleResourceListResponse(songs.take(20), next = "next")
        assertEquals(first.data, collectPages(first, 20, maxPages = 1) { error("extra request") })
    }

    @Test fun interruptedRemoteMutationsNeverCommitLocalChanges() = runBlocking {
        for (failure in listOf(IOException(), CancellationException(), AppleApiException(403, "denied"))) {
            var changed = false
            val result = runCatching {
                applyPlaylistChange(false, { throw failure }) { changed = true }
            }
            assertSame(failure, result.exceptionOrNull())
            assertFalse(changed)
        }
    }

    @Test fun localChoiceIsExplicitAndSkipsRemoteCall() = runBlocking {
        val actions = mutableListOf<String>()
        applyPlaylistChange(true, { error("unexpected remote mutation") }) { actions += "local" }
        applyPlaylistChange(false, { actions += "remote" }) { actions += "commit" }
        assertEquals(listOf("local", "remote", "commit"), actions)
    }

    @Test fun searchIncludesUncachedPlaylistSixteenAndPrefersCachedMatches() = runBlocking {
        val match = findContainingPlaylist(track, playlists, { null }) {
            if (it == playlists.last()) listOf(track) else emptyList()
        }
        assertEquals(playlists.last(), match)
        val cached = findContainingPlaylist(track, playlists, {
            if (it == playlists.last()) listOf(track.copy(catalogId = "123")) else null
        }) { error("unexpected network request") }
        assertEquals(match, cached)
    }

    @Test fun cachedPlaylistMissIsRecheckedBeforeReportingAbsence() = runBlocking {
        val existing = playlists.first()
        val match = findContainingPlaylist(
            track, listOf(existing), cached = { emptyList() },
            refresh = { listOf(existing) }, load = { listOf(track) },
        )
        assertEquals(existing, match)
    }

    @Test fun searchRefreshesMembershipAndSkipsRemovedPlaylists() = runBlocking {
        val added = playlists.last()
        val match = findContainingPlaylist(
            track, listOf(playlists.first()), cached = { emptyList() },
            refresh = { listOf(added) },
        ) {
            assertEquals(added, it)
            listOf(track)
        }
        assertEquals(added, match)
    }

    @Test fun cachedHitWorksOfflineButFailedRefreshIsNotAnEmptyResult() = runBlocking {
        val match = findContainingPlaylist(
            track, playlists, cached = { listOf(track) },
            refresh = { error("cached match should not use the network") },
        ) { error("unexpected track request") }
        assertEquals(playlists.first(), match)
        val offline = IOException("offline")
        val failure = runCatching {
            findContainingPlaylist(
                track, playlists, cached = { emptyList() }, refresh = { throw offline },
            ) { emptyList() }
        }
        assertSame(offline, failure.exceptionOrNull())
    }

    @Test fun incompleteSearchIsDistinctFromNoMatch() = runBlocking {
        val result = runCatching { findContainingPlaylist(track, playlists, { null }) { throw IOException() } }
        assertTrue(result.exceptionOrNull() is IOException)
        assertNull(findContainingPlaylist(track, playlists, { null }) { emptyList() })
    }
}
