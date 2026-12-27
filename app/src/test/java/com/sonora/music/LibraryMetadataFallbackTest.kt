package com.sonora.music

import com.sonora.music.api.AppleArtwork
import com.sonora.music.api.AppleAttributes
import com.sonora.music.api.AppleRelationships
import com.sonora.music.api.AppleResource
import com.sonora.music.api.AppleTrackRelationship
import com.sonora.music.data.isApplePlaceholderText
import com.sonora.music.data.toAlbum
import com.sonora.music.data.toTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryMetadataFallbackTest {
    @Test
    fun recognizesLocalizedApplePlaceholders() {
        assertTrue(isApplePlaceholderText("Неизвестно"))
        assertTrue(isApplePlaceholderText("  неизвестный исполнитель "))
        assertTrue(isApplePlaceholderText("Unknown"))
        assertTrue(isApplePlaceholderText("Unknown Artist"))
        assertTrue(isApplePlaceholderText("Inconnu"))
        assertTrue(isApplePlaceholderText("알 수 없음"))
        assertTrue(isApplePlaceholderText("   "))
        assertFalse(isApplePlaceholderText("Daft Punk"))
        assertFalse(isApplePlaceholderText("Кино"))
    }

    @Test
    fun fallsBackFromPlaceholderLibraryFieldsToAlbumArtistAndCatalog() {
        val catalogSong = AppleResource(
            id = "1440857781",
            type = "songs",
            attributes = AppleAttributes(
                name = "Instant Crush",
                artistName = "Daft Punk",
                albumName = "Random Access Memories",
                artwork = AppleArtwork(url = "https://example.com/{w}x{h}bb.jpg"),
                durationInMillis = 337_000L,
            ),
        )
        val librarySong = AppleResource(
            id = "i.abc123",
            type = "library-songs",
            attributes = AppleAttributes(
                name = "Неизвестно",
                artistName = "Неизвестный исполнитель",
                albumName = "Неизвестный альбом",
            ),
            relationships = AppleRelationships(
                catalog = AppleTrackRelationship(data = listOf(catalogSong)),
            ),
        )

        val track = librarySong.toTrack(storefront = "ru")
        assertNotNull(track)
        assertEquals("Instant Crush", track!!.title)
        assertEquals("Daft Punk", track.artist)
        assertEquals("Random Access Memories", track.album)
        assertEquals("1440857781", track.catalogId)
        assertEquals("https://example.com/{w}x{h}bb.jpg", track.artworkUrl)
        assertEquals(337_000L, track.durationMs)
    }

    @Test
    fun fallsBackToAlbumArtistWhenArtistIsPlaceholder() {
        val librarySong = AppleResource(
            id = "i.local99",
            type = "library-songs",
            attributes = AppleAttributes(
                name = "Demo Track",
                artistName = "Неизвестно",
                albumArtistName = "My Local Band",
                albumName = "Demos",
            ),
        )

        val track = librarySong.toTrack(storefront = "ru")
        assertNotNull(track)
        assertEquals("Demo Track", track!!.title)
        assertEquals("My Local Band", track.artist)
        assertEquals("Demos", track.album)
    }

    @Test
    fun albumFallsBackToCatalogWhenLibraryAlbumIsPlaceholder() {
        val catalogAlbum = AppleResource(
            id = "999888",
            type = "albums",
            attributes = AppleAttributes(
                name = "Discovery",
                artistName = "Daft Punk",
                artwork = AppleArtwork(url = "https://example.com/album/{w}x{h}bb.jpg"),
            ),
        )
        val libraryAlbum = AppleResource(
            id = "l.alb1",
            type = "library-albums",
            attributes = AppleAttributes(
                name = "Неизвестный альбом",
                artistName = "Unknown",
            ),
            relationships = AppleRelationships(
                catalog = AppleTrackRelationship(data = listOf(catalogAlbum)),
            ),
        )

        val album = libraryAlbum.toAlbum(storefront = "ru", forceLibrary = true)
        assertNotNull(album)
        assertEquals("Discovery", album!!.title)
        assertEquals("Daft Punk", album.artist)
        assertEquals("https://example.com/album/{w}x{h}bb.jpg", album.artworkUrl)
    }
}
