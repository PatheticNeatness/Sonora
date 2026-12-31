package com.takt.music

import com.takt.music.core.OfflineKind
import com.takt.music.core.OfflineTrack
import com.takt.music.core.Track
import com.takt.music.download.DownloadConnection
import com.takt.music.download.DownloadQueueStore
import com.takt.music.download.PendingDownload
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.net.SocketException

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class DownloadRecoveryTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun connectionDropKeepsFirstSongAheadOfRestOfPlaylist() = runTest {
        var connected = true
        val work = mutableListOf<Int>()
        val spinner = mutableListOf<Boolean>()
        val gate = DownloadConnection({ connected || testScheduler.currentTime >= 40_000 },
            { testScheduler.currentTime >= 50_000 }, { testScheduler.currentTime })
        gate.run({ spinner += it }, {}, { fail() }) {
            work += 1
            if (connected) {
                connected = false
                throw SocketException("Network changed")
            }
            assertTrue(testScheduler.currentTime >= 50_000)
        }
        gate.run({}, {}, { fail() }) { work += 2 }
        assertEquals(listOf(1, 1, 2), work)
        assertTrue(spinner.contains(true))
        assertFalse(spinner.last())
    }

    @Test fun privateNetworksCanRecoverEvenWithoutAndroidValidation() = runTest {
        val gate = DownloadConnection({ testScheduler.currentTime >= 6000L }, { false }, { testScheduler.currentTime })
        gate.run({}, {}, { fail() }) { assertEquals(36_000L, testScheduler.currentTime) }
    }

    @Test fun longOutageParksWorkAndCanResumeWithoutConsumingTheQueue() = runTest {
        var online = false
        var attempts = 0
        val gate = DownloadConnection({ online }, { online }, { testScheduler.currentTime })
        gate.run({}, {}, {
            assertEquals(900_000L, testScheduler.currentTime)
            assertEquals(0, attempts)
            online = true
        }) { attempts++ }
        assertEquals(1, attempts)
    }

    @Test fun cancellationAndAccountChangeStopAWaitingTransfer() = runTest {
        val gate = DownloadConnection({ false }, { false }, { testScheduler.currentTime })
        val waiting = CompletableDeferred<Unit>()
        val worker = launch {
            gate.run({ if (it) waiting.complete(Unit) }, {}, { fail() }) { fail() }
        }
        waiting.await()
        worker.cancelAndJoin()
        val accountChanged = IOException("Account changed")
        val result = runCatching {
            gate.run({}, { if (testScheduler.currentTime > 0) throw accountChanged }, { fail() }) { fail() }
        }
        assertSame(accountChanged, result.exceptionOrNull())
    }

    @Test fun retriesAreBoundedAndDoNotRepeatPermanentFailures() = runTest {
        val gate = DownloadConnection({ true }, { true }, { testScheduler.currentTime })
        for (error in listOf(IOException("No space left"), IOException("HTTP 503"),
                CancellationException("stopped"), SocketException("Network changed"))) {
            var attempts = 0
            val result = runCatching {
                gate.run({}, {}, { fail() }) { attempts++; throw error }
            }
            assertSame(error, result.exceptionOrNull())
            assertEquals(if (error is SocketException) 3 else 1, attempts)
        }
    }

    @Test fun queueRestartPreservesOrderAndSkipsCommittedRemovedOrOtherAccountWork() {
        val file = File(folder.root, "pending.json")
        val store = DownloadQueueStore(file)
        fun track(id: String) = Track(id, "Song", "Artist", enhancedHls = "expired-url")
        val items = listOf(
            PendingDownload(track("1"), null, 2),
            PendingDownload(track("2"), null, 2),
            PendingDownload(track("3"), "original", 2),
            PendingDownload(track("4"), "removed", 2),
            PendingDownload(track("5"), null, 3),
            PendingDownload(track("6"), null, null),
        )
        store.save(items)
        assertFalse(file.readText().contains("expired-url"))
        val saved = listOf(
            OfflineTrack(track("1"), OfflineKind.FULL, "new", "main"),
            OfflineTrack(track("3"), OfflineKind.FULL, "original", "main"),
        )
        val restart = DownloadQueueStore(file)
        assertEquals(listOf("2", "3"), restart.restore(2, saved).map { it.track.id })
        assertEquals(listOf("6"), restart.restore(null, saved).map { it.track.id })
        restart.save(emptyList())
        assertFalse(file.exists())
    }
}
