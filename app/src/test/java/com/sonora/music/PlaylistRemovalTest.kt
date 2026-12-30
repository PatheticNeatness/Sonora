package com.sonora.music

import com.sonora.music.api.AppleAttributes
import com.sonora.music.api.ApplePlayParams
import com.sonora.music.api.AppleRelationships
import com.sonora.music.api.AppleResource
import com.sonora.music.api.AppleTrackRelationship
import com.sonora.music.core.AppLanguage
import com.sonora.music.core.Track
import com.sonora.music.data.matchesInPlaylist
import com.sonora.music.ui.stringsFor
import com.sonora.music.api.resolvePlaylistRemoval
import com.sonora.music.api.requireSameAccount
import com.sonora.music.api.AppleApiException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistRemovalTest {
    private val resources = listOf(
        AppleResource(id = "i.1", type = "library-songs", attributes = AppleAttributes(name = "First")),
        AppleResource(
            id = "i.2",
            type = "library-songs",
            attributes = AppleAttributes(
                name = "Second",
                playParams = ApplePlayParams(catalogId = "222"),
            ),
        ),
        AppleResource(
            id = "i.3",
            type = "library-songs",
            attributes = AppleAttributes(name = "Third"),
            relationships = AppleRelationships(
                catalog = AppleTrackRelationship(data = listOf(AppleResource(id = "333", type = "songs"))),
            ),
        ),
        AppleResource(id = "i.4", type = "library-music-videos"),
    )

    @Test fun resolvesOnlyClickedLibraryEntry() {
        val selected = Track("111", "First", "Artist", isLibrary = true, libraryId = "i.1")
        assertEquals("i.1" to "library-songs", resolvePlaylistRemoval(resources, selected))
    }

    @Test fun matchesPlayParamsEvenWithUnrelatedIncompleteRows() {
        val selected = Track("222", "Second", "Artist", catalogId = "222")
        assertEquals("i.2" to "library-songs", resolvePlaylistRemoval(resources + AppleResource(), selected))
    }

    @Test fun matchesIncludedCatalogRelationship() {
        val selected = Track("333", "Third", "Artist", catalogId = "333")
        assertEquals("i.3" to "library-songs", resolvePlaylistRemoval(resources, selected))
    }

    @Test fun rejectsMissingAmbiguousAndIncompleteReferences() {
        val selected = Track("222", "Second", "Artist", catalogId = "222")
        for (invalid in listOf(resources.drop(2), resources + resources[1], listOf(resources[1].copy(type = "")))) {
            assertThrows(AppleApiException::class.java) { resolvePlaylistRemoval(invalid, selected) }
        }
    }

    @Test fun retriesCannotChangeAccounts() {
        requireSameAccount("a", "a")
        assertThrows(AppleApiException::class.java) { requireSameAccount("a", "b") }
        assertThrows(AppleApiException::class.java) { requireSameAccount("a", null) }
    }

    @Test fun playlistMembershipMatchesCatalogLibraryAndUploadedCloudTracks() {
        val librarySong = Track(
            id = "i.song1",
            title = "Starlight",
            artist = "Muse",
            album = "Black Holes",
            durationMs = 240_000L,
            isLibrary = true,
            libraryId = "i.song1",
            catalogId = "999",
        )
        val playlistEntryByCatalog = Track(
            id = "i.plEntry7",
            title = "Starlight",
            artist = "Muse",
            isLibrary = true,
            libraryId = "i.plEntry7",
            catalogId = "999",
        )
        assertTrue(librarySong.matchesInPlaylist(playlistEntryByCatalog))

        // Uploaded cloud-only tracks have no catalog ID and can have distinct library-song vs playlist-track IDs.
        val uploadedSong = Track(
            id = "i.uploadSong",
            title = "Suliman",
            artist = "Infected Mushroom",
            album = "Vicious Delicious",
            durationMs = 371_000L,
            isLibrary = true,
            libraryId = "i.uploadSong",
            catalogId = null,
        )
        val uploadedPlaylistEntry = Track(
            id = "i.uploadPlaylistItem",
            title = "Suliman",
            artist = "Infected Mushroom",
            album = "Vicious Delicious",
            durationMs = 371_500L,
            isLibrary = true,
            libraryId = "i.uploadPlaylistItem",
            catalogId = null,
        )
        val differentUploadedSong = uploadedPlaylistEntry.copy(id = "i.other", libraryId = "i.other", title = "Heavyweight")
        assertTrue(uploadedSong.matchesInPlaylist(uploadedPlaylistEntry))
        assertFalse(uploadedSong.matchesInPlaylist(differentUploadedSong))

        for (lang in listOf(AppLanguage.ENGLISH, AppLanguage.RUSSIAN, AppLanguage.FRENCH, AppLanguage.KOREAN)) {
            val s = stringsFor(lang)
            assertTrue(s.inPlaylistStatus.isNotBlank())
            assertTrue(s.notInPlaylistStatus.isNotBlank())
            assertTrue(s.checkingPlaylistMembership.isNotBlank())
            assertTrue(s.alreadyInPlaylistMessage("Song", "Mix").contains("Song"))
        }
    }
}
