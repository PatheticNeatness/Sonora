package com.sonora.music

import com.sonora.music.core.OfflineKind
import com.sonora.music.core.OfflineTrack
import com.sonora.music.core.Track
import com.sonora.music.core.downloadIndex
import com.sonora.music.download.LicenseChecks
import androidx.media3.common.C
import com.sonora.music.download.LicenseReport
import com.sonora.music.download.OfflineLicenseFailure
import com.sonora.music.download.offlineLicenseExpired
import com.sonora.music.download.pendingLicenses
import com.sonora.music.download.planDownloads
import com.sonora.music.download.requireOfflineLicenses
import com.sonora.music.download.stageDownload
import com.sonora.music.ui.collectionDownloads
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class OfflineLicenseChecksTest {
    @get:Rule val folder = TemporaryFolder()
    private val first = OfflineTrack(Track("1", "One", "Artist"), OfflineKind.FULL, "a", "main", mainPssh = "m")
    private val second = first.copy(track = Track("2", "Two", "Artist"), dirName = "b")

    @Test fun playlistSelectsOnlyMatchingMissingDownloadsOnce() {
        val library = Track("i.3", "Three", "Artist", libraryId = "i.3", libraryScope = 7)
        val split = first.copy(track = library, dirName = "c", mainKeySetId = "ok", introFile = "intro", introPssh = "i")
        val saved = listOf(first, second, split, first.copy(track = first.track.copy(id = "4"), dirName = "d",
            mainKeySetId = "ok"), first.copy(track = first.track.copy(id = "5"), dirName = "e", kind = OfflineKind.PREVIEW))
        val playlist = listOf(library.copy(catalogId = "3"), first.track, library, first.track,
            saved[3].track, saved[4].track, first.track.copy(id = "6"))
        assertEquals(listOf(split, first), saved.pendingLicenses(playlist, 7))
        assertEquals(listOf(first, second, split), saved.pendingLicenses(null, 7))
        assertEquals(listOf(first, second), saved.pendingLicenses(null, 8))
        assertTrue(saved.pendingLicenses(emptyList(), 7).isEmpty())
    }

    @Test fun overlappingPassesShareRefusalsAndSuccessAcrossDifferentOrders() = runTest {
        val checks = LicenseChecks()
        val calls = mutableListOf<String>()
        var active = 0
        suspend fun request(entry: OfflineTrack) {
            assertEquals(0, active++)
            calls += entry.dirName
            delay(10)
            active--
            if (entry == first) throw IOException("refused")
        }
        val periodic = async { checks.run(listOf(first, second), 7, ::request) }
        val playlist = async { checks.run(listOf(second, first, second), 7, ::request) }
        val single = async { checks.run(listOf(first), 7, ::request) }
        val download = async { checks.exclusive { assertEquals(0, active); delay(5) } }
        assertEquals(LicenseReport(2, 1), periodic.await())
        assertEquals(LicenseReport(2, 1), playlist.await())
        assertEquals(LicenseReport(1, 1), single.await())
        download.await()
        assertEquals(listOf("a", "b"), calls)
        assertEquals(LicenseReport(1, 1), checks.run(listOf(first), 7, ::request))
        assertEquals(listOf("a", "b", "a"), calls)
    }

    @Test fun stoppingBackgroundJobLetsWaitingManualCheckFinish() = runTest {
        val checks = LicenseChecks()
        val started = CompletableDeferred<Unit>()
        val periodic = async {
            checks.run(listOf(first), 7, { started.complete(Unit); awaitCancellation() })
        }
        started.await()
        var manualCalls = 0
        val manual = async(start = CoroutineStart.UNDISPATCHED) {
            checks.run(listOf(first), 7, { manualCalls++ })
        }
        periodic.cancelAndJoin()
        assertEquals(LicenseReport(1, 0), manual.await())
        assertEquals(1, manualCalls)
    }

    @Test fun cloudAudioStaysRemovableButDoesNotCountAsReady() {
        val tracks = listOf(first.track, second.track)
        val index = listOf(first, second.copy(mainKeySetId = "ok")).downloadIndex()
        val counts = collectionDownloads(tracks, index, emptyMap())
        assertEquals(2, counts.saved)
        assertEquals(1, counts.full)
        assertFalse(counts.allFull)
        val plan = planDownloads(tracks, index, emptyMap())
        assertEquals(setOf(first.track.stableKey), plan.queued.keys)
        assertTrue(planDownloads(tracks, index, plan.queued).queued.isEmpty())
    }

    @Test fun unknownLicenseDurationIsNotTreatedAsExpired() {
        assertFalse(offlineLicenseExpired(C.TIME_UNSET, C.TIME_UNSET))
        assertFalse(offlineLicenseExpired(C.TIME_UNSET, 86_400L))
        assertFalse(offlineLicenseExpired(86_400L, C.TIME_UNSET))
        assertFalse(offlineLicenseExpired(86_400L, 3_600L))
        assertTrue(offlineLicenseExpired(0L, 0L))
        assertTrue(offlineLicenseExpired(0L, 3_600L))
        assertTrue(offlineLicenseExpired(86_400L, 0L))
    }

    @Test fun newProtectedDownloadsRequireEveryLicense() = runTest {
        assertEquals("main-id" to null, requireOfflineLicenses("main", null) { "$it-id" })
        assertEquals("main-id" to "intro-id", requireOfflineLicenses("main", "intro") { "$it-id" })
        for (missing in listOf("main", "intro")) {
            for (refused in listOf(false, true)) {
                val result = runCatching {
                    requireOfflineLicenses("main", "intro") {
                        if (it != missing) "ok" else if (refused) throw IOException("refused") else " "
                    }
                }
                assertTrue(result.exceptionOrNull() is OfflineLicenseFailure)
            }
        }
        val cancelled = CancellationException("stopped")
        val error = runCatching { requireOfflineLicenses("main", null) { throw cancelled } }.exceptionOrNull()
        assertSame(cancelled, error)
    }

    @Test fun incompleteLicensesDiscardOnlyTheStagedFiles() = runTest {
        val old = folder.newFolder("preview")
        val preview = File(old, "clip").apply { writeText("keep") }
        for (entry in listOf(first, first.copy(mainKeySetId = "ok", introFile = "intro", introPssh = "i"))) {
            val result = runCatching {
                stageDownload(folder.root, { dir ->
                    File(dir, "main").writeText("complete audio")
                    entry.copy(dirName = dir.name)
                }) { fail("Published an unlicensed download") }
            }
            assertTrue(result.exceptionOrNull() is OfflineLicenseFailure)
            assertEquals(listOf(old), folder.root.listFiles()!!.toList())
            assertEquals("keep", preview.readText())
        }
    }
}
