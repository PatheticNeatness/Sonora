package com.sonora.music

import com.sonora.music.api.AppleAttributes
import com.sonora.music.api.ApplePlayParams
import com.sonora.music.api.AppleRelationships
import com.sonora.music.api.AppleResource
import com.sonora.music.api.AppleTrackRelationship
import com.sonora.music.core.Track
import com.sonora.music.data.remainingPlaylistTrackRefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    @Test fun removesOnlyTheClickedLibraryEntryAndPreservesOrder() {
        val selected = Track("111", "First", "Artist", isLibrary = true, libraryId = "i.1")
        assertEquals(
            listOf(
                "i.2" to "library-songs",
                "i.3" to "library-songs",
                "i.4" to "library-music-videos",
            ),
            remainingPlaylistTrackRefs(resources, selected),
        )
    }

    @Test fun matchesByPlayParamsCatalogIdWhenLibraryIdIsMissing() {
        val selected = Track("222", "Second", "Artist", catalogId = "222")
        assertEquals(
            listOf(
                "i.1" to "library-songs",
                "i.3" to "library-songs",
                "i.4" to "library-music-videos",
            ),
            remainingPlaylistTrackRefs(resources, selected),
        )
    }

    @Test fun matchesByIncludedCatalogRelationshipWhenLibraryIdIsMissing() {
        val selected = Track("333", "Third", "Artist", catalogId = "333")
        assertEquals(
            listOf(
                "i.1" to "library-songs",
                "i.2" to "library-songs",
                "i.4" to "library-music-videos",
            ),
            remainingPlaylistTrackRefs(resources, selected),
        )
    }

    @Test fun returnsNullWhenSongIsNotInThePlaylist() {
        val selected = Track("444", "Missing", "Artist", catalogId = "444")
        assertNull(remainingPlaylistTrackRefs(resources, selected))
    }
}
