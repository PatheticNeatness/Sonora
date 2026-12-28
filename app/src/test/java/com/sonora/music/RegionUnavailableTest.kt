package com.sonora.music

import com.sonora.music.api.AppleAttributes
import com.sonora.music.api.ApplePlayParams
import com.sonora.music.api.AppleRelationships
import com.sonora.music.api.AppleResource
import com.sonora.music.api.AppleTrackRelationship
import com.sonora.music.data.toTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RegionUnavailableTest {
    @Test fun librarySongWithBlankPlayParamsIsMarkedRegionUnavailable() {
        val resource = AppleResource(
            id = "i.NJv8WzQSl8QXam2",
            type = "library-songs",
            attributes = AppleAttributes(
                name = "Lies (feat. H. Kenneth)",
                artistName = "Syence",
                playParams = ApplePlayParams(),
            ),
        )
        val track = resource.toTrack("ru")!!
        assertTrue(track.regionUnavailable)
        assertEquals("library-songs", track.libraryEntityType)
        assertEquals("i.NJv8WzQSl8QXam2", track.libraryId)
    }

    @Test fun normalLibrarySongIsNotMarkedUnavailable() {
        val resource = AppleResource(
            id = "i.EYVApY4Hm2a47Kv",
            type = "library-songs",
            attributes = AppleAttributes(
                name = "Path",
                artistName = "Apocalyptica",
                playParams = ApplePlayParams(id = "i.EYVApY4Hm2a47Kv", kind = "song", isLibrary = true),
            ),
        )
        val track = resource.toTrack("ru")!!
        assertFalse(track.regionUnavailable)
        assertEquals("library-songs", track.libraryEntityType)
    }

    @Test fun librarySongWithCatalogRelationshipIsNotMarkedUnavailable() {
        val resource = AppleResource(
            id = "i.1",
            type = "library-songs",
            attributes = AppleAttributes(
                name = "Third",
                artistName = "Artist",
                playParams = ApplePlayParams(),
            ),
            relationships = AppleRelationships(
                catalog = AppleTrackRelationship(data = listOf(AppleResource(id = "333", type = "songs"))),
            ),
        )
        val track = resource.toTrack("ru")!!
        assertFalse(track.regionUnavailable)
        assertEquals("333", track.catalogId)
    }

    @Test fun catalogSongIsNeverMarkedUnavailable() {
        val resource = AppleResource(
            id = "1496871872",
            type = "songs",
            attributes = AppleAttributes(name = "Path", artistName = "Apocalyptica"),
        )
        val track = resource.toTrack("ru")!!
        assertFalse(track.regionUnavailable)
        assertEquals(null, track.libraryEntityType)
    }
}
