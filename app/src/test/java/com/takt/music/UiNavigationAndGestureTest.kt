package com.takt.music

import androidx.compose.ui.graphics.Color
import com.takt.music.api.AppleMusicApi
import com.takt.music.core.AlbumPopularTracks
import com.takt.music.core.AppIconManager
import com.takt.music.core.AppIconOption
import com.takt.music.core.AppLanguage
import com.takt.music.core.AppPrefsBackup
import com.takt.music.core.ExpressiveSeedPalette
import com.takt.music.core.OfflineKind
import com.takt.music.core.OfflineTrack
import com.takt.music.core.Playlist
import com.takt.music.core.PlaylistSortOption
import com.takt.music.core.ProgressBarPassedEffect
import com.takt.music.core.SongDownloadFilter
import com.takt.music.core.Track
import com.takt.music.core.downloadIndex
import com.takt.music.core.sortedWithPinned
import com.takt.music.data.applyCustomTrackOrder
import com.takt.music.data.mergePlaylistsWithCachedMetadata
import com.takt.music.data.moveItem
import com.takt.music.data.playlistTrackOrderKey
import com.takt.music.ui.ArtworkColorPalette
import com.takt.music.ui.filterLibrarySongs
import com.takt.music.ui.liftForPassedAccent
import com.takt.music.ui.nextNowPlayingDismissOffset
import com.takt.music.ui.pillNavMetricsForTabCount
import com.takt.music.ui.resolvePassedEffectColors
import com.takt.music.ui.resolveSoftGlideDirectDeltaPx
import com.takt.music.ui.resolveSoftGlidePreRollPx
import com.takt.music.ui.sampleCyclicColor
import com.takt.music.ui.shouldDismissNowPlaying
import com.takt.music.ui.softGlideDurationMs
import com.takt.music.ui.stringsFor
import kotlinx.serialization.json.Json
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
    fun softGlideDirectDeltaClampsToListBounds() {
        assertEquals(
            240f,
            resolveSoftGlideDirectDeltaPx(
                itemOffsetPx = 240,
                scrollOffsetPx = 0,
                distanceFromTopPx = 100f,
                distanceFromBottomPx = 600f,
                canScrollBackward = true,
                canScrollForward = true,
            ),
            0.01f,
        )
        // Near bottom: clamp downward delta to remaining scrollable distance.
        assertEquals(
            120f,
            resolveSoftGlideDirectDeltaPx(
                itemOffsetPx = 500,
                scrollOffsetPx = 0,
                distanceFromTopPx = null,
                distanceFromBottomPx = 120f,
                canScrollBackward = true,
                canScrollForward = true,
            ),
            0.01f,
        )
        // Already at bottom: no movement needed even if item sits below top edge.
        assertEquals(
            0f,
            resolveSoftGlideDirectDeltaPx(
                itemOffsetPx = 500,
                scrollOffsetPx = 0,
                distanceFromTopPx = null,
                distanceFromBottomPx = 0f,
                canScrollBackward = true,
                canScrollForward = false,
            ),
            0.01f,
        )
        // Upward glide clamps to distance from top.
        assertEquals(
            -80f,
            resolveSoftGlideDirectDeltaPx(
                itemOffsetPx = -200,
                scrollOffsetPx = 0,
                distanceFromTopPx = 80f,
                distanceFromBottomPx = null,
                canScrollBackward = true,
                canScrollForward = true,
            ),
            0.01f,
        )
    }

    @Test
    fun softGlidePreRollCapsToActualScrollDistanceWhenAnchorStaysVisible() {
        // Far jump (anchor scrolled off-screen): full glide distance.
        assertEquals(
            420f,
            resolveSoftGlidePreRollPx(
                scrollingForward = true,
                glidePx = 420f,
                startItemOffsetBefore = 0,
                startItemOffsetAfter = null,
            ),
            0.01f,
        )
        // Short forward jump (list moved 110px down): pre-roll stays within 110px.
        assertEquals(
            110f,
            resolveSoftGlidePreRollPx(
                scrollingForward = true,
                glidePx = 420f,
                startItemOffsetBefore = 0,
                startItemOffsetAfter = -110,
            ),
            0.01f,
        )
        // Short backward jump (list moved 95px up): pre-roll stays within 95px.
        assertEquals(
            95f,
            resolveSoftGlidePreRollPx(
                scrollingForward = false,
                glidePx = 420f,
                startItemOffsetBefore = 0,
                startItemOffsetAfter = 95,
            ),
            0.01f,
        )
        // No actual movement: zero pre-roll.
        assertEquals(
            0f,
            resolveSoftGlidePreRollPx(
                scrollingForward = true,
                glidePx = 420f,
                startItemOffsetBefore = -20,
                startItemOffsetAfter = -20,
            ),
            0.01f,
        )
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

    @Test
    fun passedProgressColorsLiftDarkArtworkAndWrapSeamlessly() {
        val darkNavy = Color(0xFF1F3552)
        val lifted = liftForPassedAccent(darkNavy, onDarkSurface = true)
        assertTrue(maxOf(lifted.red, lifted.green, lifted.blue) > 0.90f)
        assertEquals(darkNavy, liftForPassedAccent(darkNavy, onDarkSurface = false))

        val vibrant = resolvePassedEffectColors(
            palette = ArtworkColorPalette.Default,
            onDarkSurface = true,
            primary = Color(0xFF6750A4),
            secondary = Color(0xFF625B71),
            tertiary = Color(0xFF7D5260),
        )
        assertEquals(4, vibrant.size)
        assertEquals(Color.White, vibrant.first())

        val monochrome = resolvePassedEffectColors(
            palette = ArtworkColorPalette(
                base = Color(0xFF181818),
                primary = Color(0xFF323232),
                secondary = Color(0xFF343434),
                accent = Color(0xFF363636),
            ),
            onDarkSurface = true,
            primary = Color(0xFF6750A4),
            secondary = Color(0xFF625B71),
            tertiary = Color(0xFF7D5260),
        )
        assertEquals(4, monochrome.size)
        assertTrue(monochrome[1] != monochrome[2])

        val atZero = sampleCyclicColor(vibrant, 0f)
        val atOne = sampleCyclicColor(vibrant, 1f)
        val atNegOne = sampleCyclicColor(vibrant, -1f)
        assertEquals(atZero.red, atOne.red, 0.001f)
        assertEquals(atZero.green, atNegOne.green, 0.001f)
        assertEquals(atZero.blue, atOne.blue, 0.001f)
    }

    @Test
    fun passedProgressEffectBackupDefaultsAndLocalizesAcrossAllLanguages() {
        val json = Json { ignoreUnknownKeys = true }
        val legacyRestored = json.decodeFromString<AppPrefsBackup>("{}")
        assertEquals(ProgressBarPassedEffect.NONE.name, legacyRestored.nowPlayingProgressBarPassedEffect)

        val languages = listOf(AppLanguage.ENGLISH, AppLanguage.RUSSIAN, AppLanguage.FRENCH, AppLanguage.KOREAN)
        for (lang in languages) {
            val s = stringsFor(lang)
            assertTrue(s.progressPassedEffectTitle.isNotBlank())
            assertTrue(s.progressPassedEffectSubtitle.isNotBlank())
            assertTrue(s.popularTrackLabel.isNotBlank())
            assertTrue(s.reorderSongs.isNotBlank())
            assertTrue(s.reorderSongsHint.isNotBlank())
            assertTrue(s.resetTrackOrder.isNotBlank())
            assertTrue(s.playlistOrderSavedCloud.isNotBlank())
            assertTrue(s.playlistOrderSavedLocal.isNotBlank())
            assertTrue(s.playlistOrderResetNotice.isNotBlank())
            for (effect in ProgressBarPassedEffect.entries) {
                assertTrue(s.progressPassedEffectLabel(effect).isNotBlank())
            }
        }
    }

    @Test
    fun playlistReorderHelpersHandleMovesDuplicatesAdditionsAndRemovals() {
        val t1 = Track(id = "1", libraryId = "i.1", title = "One", artist = "A")
        val t2 = Track(id = "2", libraryId = "i.2", title = "Two", artist = "A")
        val t3 = Track(id = "1", libraryId = "i.3", title = "One (Dup)", artist = "A")
        val t4 = Track(id = "4", libraryId = "i.4", title = "Four (New)", artist = "A")

        val moved = listOf(t1, t2, t3).moveItem(0, 2)
        assertEquals(listOf(t2, t3, t1), moved)
        // Out-of-bounds or same-index moves are safe no-ops.
        assertEquals(listOf(t1, t2, t3), listOf(t1, t2, t3).moveItem(1, 1))
        assertEquals(listOf(t1, t2, t3), listOf(t1, t2, t3).moveItem(-1, 2))
        assertEquals(listOf(t1, t2, t3), listOf(t1, t2, t3).moveItem(0, 99))

        // Saved custom order with a removed track ("i.deleted") and a newly added track (t4).
        val savedKeys = listOf(
            playlistTrackOrderKey(t3),
            "i.deleted",
            playlistTrackOrderKey(t1),
            playlistTrackOrderKey(t2),
        )
        val applied = applyCustomTrackOrder(listOf(t1, t2, t3, t4), savedKeys)
        assertEquals(listOf(t3, t1, t2, t4), applied)
    }

    @Test
    fun parseAppleMusicWebPopularTracksExtractsIndicatorsAndMatchesLibraryAndCatalogTracks() {
        val sampleHtml = """
            <html><head></head><body>
            <script type="application/json" id="serialized-server-data">
            [{"data":{"sections":[{"items":[
                {"id":"track-lockup - 992221994 - 992221995","title":"Take a Bow","trackNumber":1,"discNumber":1,"showPopularityIndicator":false,"contentDescriptor":{"identifiers":{"storeAdamID":"992221995"}}},
                {"id":"track-lockup - 992221994 - 992221996","title":"Starlight","trackNumber":2,"discNumber":1,"showPopularityIndicator":true,"contentDescriptor":{"identifiers":{"storeAdamID":"992221996"}}},
                {"id":"track-lockup - 992221994 - 992221997","title":"Supermassive Black Hole","trackNumber":3,"discNumber":1,"showPopularityIndicator":true,"contentDescriptor":{"identifiers":{"storeAdamID":"992221997"}}}
            ]}]}}]
            </script>
            </body></html>
        """.trimIndent()

        val parsed = AppleMusicApi.parseAppleMusicWebPopularTracks(sampleHtml)
        assertFalse(parsed.isEmpty)
        assertEquals(setOf("992221996", "992221997"), parsed.catalogIds)
        assertEquals(setOf("1:2", "1:3"), parsed.discTrackKeys)

        val nonPopular = Track(id = "992221995", title = "Take a Bow", artist = "Muse", trackNumber = 1, discNumber = 1)
        val popularByCatalog = Track(id = "992221996", title = "Starlight", artist = "Muse", catalogId = "992221996")
        val popularByLibraryDiscTrack = Track(
            id = "i.local1",
            title = "Different Edition Title",
            artist = "Muse",
            isLibrary = true,
            libraryId = "i.local1",
            trackNumber = 3,
            discNumber = 1,
        )
        val popularByTitle = Track(
            id = "i.local2",
            title = "  supermassive   black hole ",
            artist = "Muse",
            isLibrary = true,
            libraryId = "i.local2",
        )

        assertFalse(parsed.matches(nonPopular))
        assertTrue(parsed.matches(popularByCatalog))
        assertTrue(parsed.matches(popularByLibraryDiscTrack))
        assertTrue(parsed.matches(popularByTitle))
        assertFalse(AlbumPopularTracks().matches(popularByCatalog))
    }

    @Test
    fun mergePlaylistsWithCachedMetadataKeepsAllFreshPlaylistsAndBackfillsCountsAndArtwork() {
        val fresh = listOf(
            Playlist(id = "p.1", title = "Gym", trackCount = -1, artworkUrl = null, isLibrary = true),
            Playlist(id = "p.2", title = "Driving", trackCount = -1, artworkUrl = "https://img/2", isLibrary = true),
            Playlist(id = "p.3", title = "Brand New", trackCount = 5, artworkUrl = null, isLibrary = true),
        )
        val cached = mapOf(
            "p.1" to Playlist(id = "p.1", title = "Gym", trackCount = 42, artworkUrl = "https://img/1", isLibrary = true),
        )
        val merged = mergePlaylistsWithCachedMetadata(
            fresh = fresh,
            cachedById = cached,
            trackCountLookup = { if (it == "p.2") 19 else null },
            artworkLookup = { if (it == "p.3") "https://img/3" else null },
        )
        assertEquals(3, merged.size)
        assertEquals(42, merged[0].trackCount)
        assertEquals("https://img/1", merged[0].artworkUrl)
        assertEquals(19, merged[1].trackCount)
        assertEquals("https://img/2", merged[1].artworkUrl)
        assertEquals(5, merged[2].trackCount)
        assertEquals("https://img/3", merged[2].artworkUrl)

        val ordered = merged.sortedWithPinned(listOf("p.3"), PlaylistSortOption.TITLE_ASC)
        assertEquals(listOf("p.3", "p.2", "p.1"), ordered.map { it.id })
    }

    @Test
    fun taktIconOptionsAndComponentNamespaceResolveCleanly() {
        assertEquals(listOf(AppIconOption.DEFAULT, AppIconOption.DARK, AppIconOption.VELORA), AppIconOption.entries)
        assertEquals(AppIconOption.DEFAULT, AppIconOption.fromStoredName(null))
        assertEquals(AppIconOption.DARK, AppIconOption.fromStoredName("DARK_PRISM"))
        assertEquals(AppIconOption.VELORA, AppIconOption.fromStoredName("AURORA"))
        assertEquals(AppIconOption.VELORA, AppIconOption.fromStoredName("VELORA"))
        assertEquals("com.takt.music", AppIconManager.componentNamespace)
        assertEquals(ExpressiveSeedPalette.TAKT.name, AppPrefsBackup().expressiveSeedPalette)
        assertEquals("Takt", stringsFor(AppLanguage.ENGLISH).expressiveSeedLabel(ExpressiveSeedPalette.TAKT))
    }

    @Test
    fun pillNavMetricsKeepConcentricGeometryAndProportionalSlotsAcrossTabCounts() {
        for (tabs in 3..5) {
            val m = pillNavMetricsForTabCount(tabs)
            assertEquals(m.barHeightDp, m.activePillHeightDp + m.outerPaddingDp * 2)
            assertTrue(m.selectedWeight > 1.5f)
            val interiorWidth = m.maxBarWidthDp - m.outerPaddingDp * 2
            val totalWeight = m.selectedWeight + (tabs - 1)
            val unselectedSlot = interiorWidth / totalWeight
            assertTrue("Unselected slot too narrow for $tabs tabs: $unselectedSlot", unselectedSlot >= 48f)
            val activePillWidth = interiorWidth * (m.selectedWeight / totalWeight)
            assertTrue("Active pill too narrow for $tabs tabs: $activePillWidth", activePillWidth >= 125f)
        }
    }
}
