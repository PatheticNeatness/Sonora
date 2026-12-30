package com.sonora.music

import com.sonora.music.api.AppleArtwork
import com.sonora.music.api.AppleAttributes
import com.sonora.music.api.AppleRelationships
import com.sonora.music.api.AppleResource
import com.sonora.music.api.AppleText
import com.sonora.music.api.AppleTrackRelationship
import com.sonora.music.core.Album
import com.sonora.music.core.AlbumQualityTier
import com.sonora.music.core.AppLanguage
import com.sonora.music.core.AppPrefsBackup
import com.sonora.music.core.AppSettings
import com.sonora.music.core.AudioQualityInfo
import com.sonora.music.core.ReleaseDetail
import com.sonora.music.core.Track
import com.sonora.music.core.filterLibraryAlbums
import com.sonora.music.core.formatAudioQualityTrait
import com.sonora.music.core.mergeLibraryAndCatalogAlbumTracks
import com.sonora.music.core.resolveAlbumQualityBadges
import com.sonora.music.data.sameReleaseForUi
import com.sonora.music.data.toAlbum
import com.sonora.music.ui.stableOccurrenceKeys
import com.sonora.music.ui.stringsFor
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlbumAndDownloadsFeaturesTest {

    @Test
    fun libraryAlbumToAlbumPreservesCatalogMetadataAndAudioTraits() {
        val artistRes = AppleResource(
            id = "5468295",
            type = "artists",
            attributes = AppleAttributes(name = "Daft Punk"),
        )
        val catalogAlbum = AppleResource(
            id = "617154241",
            type = "albums",
            attributes = AppleAttributes(
                name = "Random Access Memories",
                artistName = "Daft Punk",
                artwork = AppleArtwork(url = "https://example.com/{w}x{h}bb.jpg"),
                url = "https://music.apple.com/us/album/random-access-memories/617154241",
                recordLabel = "Columbia",
                copyright = "℗ 2013 Daft Life Limited",
                editorialNotes = AppleText(standard = "<p>A landmark <i>electronic</i> tribute.</p>"),
                audioTraits = listOf("hi-res-lossless", "lossless", "atmos"),
                audioVariants = listOf("dolby-atmos", "lossless"),
                contentRating = "explicit",
                releaseDate = "2013-05-17",
                genreNames = listOf("Electronic", "Music"),
                trackCount = 13,
            ),
            relationships = AppleRelationships(
                artists = AppleTrackRelationship(data = listOf(artistRes)),
            ),
        )
        val libraryAlbum = AppleResource(
            id = "l.ram123",
            type = "library-albums",
            attributes = AppleAttributes(
                name = "Random Access Memories",
                artistName = "Daft Punk",
                trackCount = 13,
            ),
            relationships = AppleRelationships(
                catalog = AppleTrackRelationship(data = listOf(catalogAlbum)),
            ),
        )

        val mapped = libraryAlbum.toAlbum(storefront = "us", forceLibrary = true)
        assertNotNull(mapped)
        val album = mapped!!
        assertTrue(album.isLibrary)
        assertEquals("l.ram123", album.id)
        assertEquals("617154241", album.catalogId)
        assertEquals("5468295", album.artistId)
        assertEquals("https://music.apple.com/us/album/random-access-memories/617154241", album.appleMusicUrl)
        assertEquals("Columbia", album.recordLabel)
        assertEquals("℗ 2013 Daft Life Limited", album.copyright)
        assertEquals("A landmark electronic tribute.", album.editorialNotes)
        assertEquals(13, album.catalogTrackCount)
        assertTrue(album.isExplicit)
        assertTrue("hi-res-lossless" in album.audioTraits)
        assertTrue("atmos" in album.audioTraits)
    }

    @Test
    fun resolveAlbumQualityBadgesPrefersCatalogTraitsAndFallsBackToOffline() {
        val hiResAtmos = resolveAlbumQualityBadges(
            audioTraits = listOf("lossless", "hi-res-lossless", "atmos", "spatial"),
        )
        assertEquals(2, hiResAtmos.size)
        assertEquals("Hi-Res Lossless", hiResAtmos[0].label)
        assertEquals(AlbumQualityTier.HI_RES_LOSSLESS, hiResAtmos[0].tier)
        assertEquals("Dolby Atmos", hiResAtmos[1].label)
        assertEquals(AlbumQualityTier.DOLBY_ATMOS, hiResAtmos[1].tier)

        val losslessOnly = resolveAlbumQualityBadges(audioTraits = listOf("lossless", "lossy-stereo"))
        assertEquals(1, losslessOnly.size)
        assertEquals("Lossless", losslessOnly[0].label)

        val offlineFallback = resolveAlbumQualityBadges(
            audioTraits = emptyList(),
            offlineQualities = listOf(
                AudioQualityInfo(codec = "AAC", bitrateKbps = 256),
                AudioQualityInfo(codec = "FLAC", sampleRateHz = 96_000, bitDepth = 24, isLossless = true, isHiRes = true),
            ),
        )
        assertEquals(1, offlineFallback.size)
        assertEquals("Hi-Res Lossless", offlineFallback[0].label)
        assertEquals(AlbumQualityTier.HI_RES_LOSSLESS, offlineFallback[0].tier)

        val offlineAac = resolveAlbumQualityBadges(
            audioTraits = emptyList(),
            offlineQualities = listOf(AudioQualityInfo(codec = "AAC", bitrateKbps = 256)),
        )
        assertEquals(1, offlineAac.size)
        assertEquals("AAC 256k", offlineAac[0].label)
        assertEquals(AlbumQualityTier.LOSSY, offlineAac[0].tier)

        assertEquals("Hi-Res Lossless", formatAudioQualityTrait("hi-res-lossless"))
        assertEquals("Dolby Atmos", formatAudioQualityTrait("atmos"))
    }

    @Test
    fun filterLibraryAlbumsMatchesMultiTermQueriesAcrossTitleArtistGenreAndYear() {
        val albums = listOf(
            Album(id = "1", title = "Aeronautics", artist = "Masterplan", genre = "Power Metal", releaseDate = "2005-01-24"),
            Album(id = "2", title = "Random Access Memories", artist = "Daft Punk", genre = "Electronic", releaseDate = "2013-05-17"),
            Album(id = "3", title = "Discovery", artist = "Daft Punk", genre = "Electronic", releaseDate = "2001-03-12"),
        )

        assertEquals(3, filterLibraryAlbums(albums, "   ").size)
        assertEquals(listOf("1"), filterLibraryAlbums(albums, "masterplan aero").map { it.id })
        assertEquals(listOf("2"), filterLibraryAlbums(albums, "daft 2013").map { it.id })
        assertEquals(listOf("2", "3"), filterLibraryAlbums(albums, "electronic").map { it.id })
        assertTrue(filterLibraryAlbums(albums, "metallica").isEmpty())
    }

    @Test
    fun downloadsCompactModeDefaultsFalseAndRoundTripsBackup() {
        assertFalse(AppSettings().downloadsCompactMode)
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val encoded = json.encodeToString(AppPrefsBackup.serializer(), AppPrefsBackup(downloadsCompactMode = true))
        val decoded = json.decodeFromString(AppPrefsBackup.serializer(), encoded)
        assertTrue(decoded.downloadsCompactMode)
    }

    @Test
    fun sameReleaseForUiDetectsAlbumMetadataChanges() {
        val base = ReleaseDetail(
            id = "l.alb1",
            title = "Discovery",
            artist = "Daft Punk",
            tracks = emptyList(),
            isLibrary = true,
        )
        val enriched = base.copy(
            catalogId = "697194953",
            recordLabel = "Warner Music",
            audioTraits = listOf("lossless"),
        )
        assertFalse(sameReleaseForUi(base, enriched))
        assertTrue(sameReleaseForUi(enriched, enriched.copy()))
    }

    @Test
    fun newStringsAreLocalizedInAllSupportedLanguages() {
        val languages = listOf(
            AppLanguage.ENGLISH,
            AppLanguage.RUSSIAN,
            AppLanguage.FRENCH,
            AppLanguage.KOREAN,
        )
        for (lang in languages) {
            val s = stringsFor(lang)
            assertTrue(s.downloadsCompactView.isNotBlank())
            assertTrue(s.downloadsFullView.isNotBlank())
            assertTrue(s.aboutAlbum.isNotBlank())
            assertTrue(s.albumDetailsTitle.isNotBlank())
            assertTrue(s.showInAppleMusic.isNotBlank())
            assertTrue(s.openOnAppleMusicWeb.isNotBlank())
            assertTrue(s.albumNotFoundInAppleMusic.isNotBlank())
            assertTrue(s.libraryAlbumsSearchPlaceholder.isNotBlank())
            assertTrue(s.noMatchingAlbumsTitle.isNotBlank())
            assertTrue(s.noMatchingLibraryAlbumsMessage("test").contains("test"))
            assertTrue(s.albumOfflineSummary(3, 10, "120 MB").contains("120 MB"))
            assertTrue(s.loadAlbumFromAppleMusic.isNotBlank())
            assertTrue(s.showLibraryTracksOnly.isNotBlank())
            assertTrue(s.fullAppleMusicTracklistTitle.isNotBlank())
            assertTrue(s.notOnDeviceTag.isNotBlank())
            assertTrue(s.notInLibraryTag.isNotBlank())
            assertTrue(s.albumDeviceComparisonSummary(2, 8, 6).contains("2"))
            assertTrue(s.addAllToLibraryWithCount(6).contains("6"))
            assertTrue(s.addedSongsToLibraryNotice(4).contains("4"))
            assertTrue(s.allAlbumTracksAlreadyInLibrary.isNotBlank())
        }
    }

    @Test
    fun mergeLibraryAndCatalogAlbumTracksPreservesLibraryEntriesAndFlagsMissingTracks() {
        val libTrack1 = Track(
            id = "1001",
            title = "Sail On",
            artist = "Masterplan",
            album = "Masterplan",
            isLibrary = true,
            libraryId = "i.lib1",
            catalogId = "1001",
            trackNumber = 0,
            durationMs = 0L,
        )
        val libLocalOnly = Track(
            id = "i.bonus",
            title = "Japan Bonus Track",
            artist = "Masterplan",
            album = "Masterplan",
            isLibrary = true,
            libraryId = "i.bonus",
        )
        val catTrack1 = Track(
            id = "1001",
            title = "Sail On",
            artist = "Masterplan",
            album = "Masterplan",
            catalogId = "1001",
            trackNumber = 1,
            durationMs = 285_000L,
            artworkUrl = "https://example.com/art.jpg",
        )
        val catTrack2 = Track(
            id = "1002",
            title = "Spirit Never Die",
            artist = "Masterplan",
            album = "Masterplan",
            catalogId = "1002",
            trackNumber = 2,
            durationMs = 327_000L,
        )

        val merged = mergeLibraryAndCatalogAlbumTracks(
            libraryTracks = listOf(libTrack1, libLocalOnly),
            catalogTracks = listOf(catTrack1, catTrack2),
        )
        assertEquals(3, merged.size)
        // Matched track keeps libraryId and enriches missing catalog fields
        assertTrue(merged[0].inLibrary)
        assertEquals("i.lib1", merged[0].track.libraryId)
        assertEquals(1, merged[0].track.trackNumber)
        assertEquals(285_000L, merged[0].track.durationMs)
        // Catalog-only track is marked not in library
        assertFalse(merged[1].inLibrary)
        assertEquals("1002", merged[1].track.id)
        // Unmatched local track is preserved at end
        assertTrue(merged[2].inLibrary)
        assertEquals("i.bonus", merged[2].track.libraryId)
    }

    @Test
    fun completeSingleTrackAlbumDetectionDistinguishesSinglesFromPartialAlbums() {
        val singleTrack = Track(id = "1", title = "Solo", artist = "Artist")
        val knownSingle = ReleaseDetail(
            id = "l.1",
            title = "Solo - Single",
            artist = "Artist",
            trackCount = 1,
            tracks = listOf(singleTrack),
            isLibrary = true,
            isSingle = true,
            catalogTrackCount = 1,
        )
        assertTrue(knownSingle.isCompleteSingleTrackAlbum(1))

        val partialMultiTrackAlbum = ReleaseDetail(
            id = "l.2",
            title = "Full LP",
            artist = "Artist",
            trackCount = 1,
            tracks = listOf(singleTrack),
            isLibrary = true,
            isSingle = false,
            catalogId = "555",
            catalogTrackCount = 12,
        )
        assertFalse(partialMultiTrackAlbum.isCompleteSingleTrackAlbum(1))

        val localOneTrackAlbum = ReleaseDetail(
            id = "l.3",
            title = "Demo",
            artist = "Artist",
            trackCount = 1,
            tracks = listOf(singleTrack),
            isLibrary = true,
            isSingle = false,
            catalogId = null,
            catalogTrackCount = 0,
        )
        assertTrue(localOneTrackAlbum.isCompleteSingleTrackAlbum(1))
    }

    @Test
    fun stableOccurrenceKeysPreserveIdentityAcrossReordersAndDuplicates() {
        val keys = stableOccurrenceKeys(listOf("a", "b", "a", "c")) { it }
        assertEquals(listOf("a#0", "b#0", "a#1", "c#0"), keys)

        val reordered = stableOccurrenceKeys(listOf("c", "b", "a")) { it }
        assertEquals(listOf("c#0", "b#0", "a#0"), reordered)
    }
}
