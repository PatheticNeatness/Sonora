package com.sonora.music

import com.sonora.music.core.AppLanguage
import com.sonora.music.core.AppPrefsBackup
import com.sonora.music.core.AppSettings
import com.sonora.music.core.Track
import com.sonora.music.data.ListeningHistoryStore
import com.sonora.music.data.buildHistoryDayGroups
import com.sonora.music.data.buildMostPlayedEntries
import com.sonora.music.playback.ListeningHistoryTracker
import com.sonora.music.ui.stringsFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Calendar
import java.util.TimeZone

class ListeningHistoryTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val utc = TimeZone.getTimeZone("UTC")

    private fun utcTime(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        Calendar.getInstance(utc).apply {
            clear()
            set(year, month - 1, day, hour, minute, 0)
        }.timeInMillis

    private fun sampleTrack(
        id: String,
        title: String = "Track $id",
        artist: String = "Artist $id",
        album: String = "Album $id",
        durationMs: Long = 180_000L,
    ) = Track(
        id = id,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
    )

    @Test
    fun storeRecordsPersistsGroupsByDayAndRanksMostPlayed() {
        val file = File(tempFolder.root, "listening_history.json")
        val store = ListeningHistoryStore(file, persistSynchronously = true)

        val songA = sampleTrack("101", title = "Sail On", artist = "Masterplan", album = "Aeronautics")
        val songB = sampleTrack("202", title = "Suliman", artist = "Infected Mushroom", album = "Vicious Delicious")

        val dec28 = utcTime(2026, 12, 28, 18, 30)
        val dec30Morning = utcTime(2026, 12, 30, 8, 15)
        val dec30Evening = utcTime(2026, 12, 30, 20, 45)
        val dec30Midday = utcTime(2026, 12, 30, 12, 0)

        store.recordListen(songA, dec28)
        store.recordListen(songA, dec30Morning)
        store.recordListen(songB, dec30Midday)
        store.recordListen(songA, dec30Evening)

        // Reload from disk to verify atomic persistence.
        val reloaded = ListeningHistoryStore(file, persistSynchronously = true)
        assertEquals(4, reloaded.current.totalPlayCount)
        assertEquals(2, reloaded.current.uniqueTrackCount)
        assertEquals(3, reloaded.playCountFor(songA))
        assertEquals(1, reloaded.playCountFor(songB))

        val dayGroups = buildHistoryDayGroups(reloaded.current, timeZone = utc)
        assertEquals(2, dayGroups.size)

        // Newest day (Dec 30) comes first with 3 total listens: Song A (2x that day, 3 total), Song B (1x).
        val latestDay = dayGroups[0]
        assertEquals(3, latestDay.totalPlaysOnDay)
        assertEquals(2, latestDay.entries.size)
        assertEquals("101", latestDay.entries[0].trackKey)
        assertEquals(dec30Evening, latestDay.entries[0].lastPlayedAtOnDay)
        assertEquals(2, latestDay.entries[0].dayPlayCount)
        assertEquals(3, latestDay.entries[0].totalPlayCount)
        assertEquals("202", latestDay.entries[1].trackKey)
        assertEquals(1, latestDay.entries[1].dayPlayCount)

        // Earlier day (Dec 28) has Song A (1x that day, 3 total).
        val olderDay = dayGroups[1]
        assertEquals(1, olderDay.totalPlaysOnDay)
        assertEquals(1, olderDay.entries.size)
        assertEquals(1, olderDay.entries[0].dayPlayCount)
        assertEquals(3, olderDay.entries[0].totalPlayCount)

        // Most played orders by count descending.
        val top = buildMostPlayedEntries(reloaded.current)
        assertEquals(listOf("101", "202"), top.map { it.trackKey })
        assertEquals(3, top[0].playCount)
        assertEquals(dec30Evening, top[0].lastPlayedAt)

        // Search filters both Recent and Most Played.
        val filteredDays = buildHistoryDayGroups(reloaded.current, query = "infected suliman", timeZone = utc)
        assertEquals(1, filteredDays.size)
        assertEquals(listOf("202"), filteredDays[0].entries.map { it.trackKey })

        // Removing a track updates stats, events, and disk.
        reloaded.removeTrack("101")
        assertEquals(1, reloaded.current.totalPlayCount)
        assertEquals(0, reloaded.playCountFor(songA))
        assertEquals(1, reloaded.playCountFor(songB))

        // Clearing empties history completely.
        reloaded.clear()
        assertEquals(0, reloaded.current.totalPlayCount)
        assertTrue(reloaded.current.events.isEmpty())
    }

    @Test
    fun backupImportMergesDisjointPlaysAndIsIdempotent() {
        val localFile = File(tempFolder.root, "local.json")
        val remoteFile = File(tempFolder.root, "remote.json")
        val local = ListeningHistoryStore(localFile, persistSynchronously = true)
        val remote = ListeningHistoryStore(remoteFile, persistSynchronously = true)

        val song = sampleTrack("555", title = "Starlight", artist = "Muse")
        local.recordListen(song, utcTime(2026, 12, 29, 10, 0))
        local.recordListen(song, utcTime(2026, 12, 29, 11, 0))
        remote.recordListen(song, utcTime(2026, 12, 28, 9, 0))

        local.importBackup(remote.current)
        assertEquals(3, local.playCountFor(song))
        assertEquals(3, local.current.events.size)

        // Importing the exact same backup a second time must not double-count.
        local.importBackup(remote.current)
        assertEquals(3, local.playCountFor(song))
        assertEquals(3, local.current.events.size)
    }

    @Test
    fun trackerIgnoresQuickSkipsAndPausedTimeAndCountsRepeatOne() {
        val recorded = mutableListOf<Pair<String, Long>>()
        val tracker = ListeningHistoryTracker { track, playedAt ->
            recorded += track.stableKey to playedAt
        }
        val song = sampleTrack("777", durationMs = 200_000L)

        // Quick 3-second skip does not record.
        tracker.startSession(song, song.durationMs, nowElapsedMs = 1_000L)
        tracker.onPlayingChanged(true, nowElapsedMs = 1_000L, wallClockMs = 100_000L)
        tracker.onTick(true, song.durationMs, nowElapsedMs = 4_000L, wallClockMs = 103_000L)
        tracker.clear()
        assertTrue(recorded.isEmpty())

        // 3s play + 60s pause + 2s play = 5s real playback -> records once.
        tracker.startSession(song, song.durationMs, nowElapsedMs = 10_000L)
        tracker.onPlayingChanged(true, nowElapsedMs = 10_000L, wallClockMs = 200_000L)
        tracker.onPlayingChanged(false, nowElapsedMs = 13_000L, wallClockMs = 203_000L)
        assertTrue(recorded.isEmpty())

        // Resuming after 60s paused does not add paused time.
        tracker.onPlayingChanged(true, nowElapsedMs = 73_000L, wallClockMs = 263_000L)
        assertTrue(recorded.isEmpty())
        tracker.onTick(true, song.durationMs, nowElapsedMs = 75_000L, wallClockMs = 265_000L)
        assertEquals(1, recorded.size)
        assertEquals("777", recorded[0].first)

        // Continuing playback, pausing/resuming, or fallback metadata update must not double-count.
        tracker.updateTrack(song.copy(artworkUrl = "file:///cover.jpg"), song.durationMs)
        tracker.onTick(true, song.durationMs, nowElapsedMs = 95_000L, wallClockMs = 285_000L)
        tracker.onTrackEnded(nowElapsedMs = 110_000L, wallClockMs = 300_000L)
        assertEquals(1, recorded.size)

        // Starting a fresh session (Repeat-One loop) counts a 2nd listen once threshold passes.
        tracker.startSession(song, song.durationMs, nowElapsedMs = 110_000L)
        tracker.onPlayingChanged(true, nowElapsedMs = 110_000L, wallClockMs = 300_000L)
        tracker.onTick(true, song.durationMs, nowElapsedMs = 115_500L, wallClockMs = 305_500L)
        assertEquals(2, recorded.size)
    }

    @Test
    fun trackerCountsShortTrackCompletedNormally() {
        val recorded = mutableListOf<String>()
        val tracker = ListeningHistoryTracker { track, _ -> recorded += track.stableKey }
        val interlude = sampleTrack("888", durationMs = 4_000L)

        tracker.startSession(interlude, interlude.durationMs, nowElapsedMs = 0L)
        tracker.onPlayingChanged(true, nowElapsedMs = 0L, wallClockMs = 10_000L)
        tracker.onTrackEnded(nowElapsedMs = 1_500L, wallClockMs = 11_500L)
        assertEquals(listOf("888"), recorded)
    }

    @Test
    fun localizedPlayCountAndDateHeadersFormatAccurately() {
        val ru = stringsFor(AppLanguage.RUSSIAN)
        assertEquals("1 раз", ru.playCountText(1))
        assertEquals("2 раза", ru.playCountText(2))
        assertEquals("4 раза", ru.playCountText(4))
        assertEquals("5 раз", ru.playCountText(5))
        assertEquals("11 раз", ru.playCountText(11))
        assertEquals("21 раз", ru.playCountText(21))
        assertEquals("22 раза", ru.playCountText(22))

        val en = stringsFor(AppLanguage.ENGLISH)
        assertEquals("1 play", en.playCountText(1))
        assertEquals("7 plays", en.playCountText(7))
        val now = utcTime(2026, 12, 30, 9, 0)
        assertEquals("Today", en.formatHistoryDayHeader(utcTime(2026, 12, 30, 0, 0), now, utc))
        assertEquals("Yesterday", en.formatHistoryDayHeader(utcTime(2026, 12, 29, 0, 0), now, utc))
        assertEquals("Dec 25, 2025", en.formatHistoryDayHeader(utcTime(2025, 12, 25, 0, 0), now, utc))

        val fr = stringsFor(AppLanguage.FRENCH)
        assertEquals("1 écoute", fr.playCountText(1))
        assertEquals("3 écoutes", fr.playCountText(3))

        val ko = stringsFor(AppLanguage.KOREAN)
        assertEquals("4회", ko.playCountText(4))
    }

    @Test
    fun bottomBarVisibilityOptionsDefaultToEnabledAndHaveLocalizedLabels() {
        val defaults = AppSettings()
        assertTrue(defaults.showDownloadsInBottomBar)
        assertTrue(defaults.showHistoryInBottomBar)

        val backupDefaults = AppPrefsBackup()
        assertTrue(backupDefaults.showDownloadsInBottomBar)
        assertTrue(backupDefaults.showHistoryInBottomBar)

        for (lang in listOf(AppLanguage.ENGLISH, AppLanguage.RUSSIAN, AppLanguage.FRENCH, AppLanguage.KOREAN)) {
            val s = stringsFor(lang)
            assertTrue(s.bottomBarTabsTitle.isNotBlank())
            assertTrue(s.showDownloadsInBottomBarTitle.isNotBlank())
            assertTrue(s.showHistoryInBottomBarTitle.isNotBlank())
            assertTrue(s.settingsQuickAccessSection.isNotBlank())
        }
    }
}
