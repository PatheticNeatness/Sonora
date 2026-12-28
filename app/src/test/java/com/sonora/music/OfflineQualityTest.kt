package com.sonora.music

import com.sonora.music.core.AudioQuality
import com.sonora.music.core.OfflineKind
import com.sonora.music.core.OfflineTrack
import com.sonora.music.core.Track
import com.sonora.music.download.LicenseChecks
import com.sonora.music.download.OfflineLicenseFailure
import com.sonora.music.download.bestOfflineCopy
import com.sonora.music.download.requireOfflineLicenses
import com.sonora.music.download.retryConnection
import com.sonora.music.download.stageDownload
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.net.SocketTimeoutException

class OfflineQualityTest {
    @get:Rule val folder = TemporaryFolder()
    private val saved = OfflineTrack(Track("test", "Song", "Artist"), OfflineKind.FULL, "old", "main", mainPssh = "m")

    @Test fun bestAvailableTierWinsWithoutTryingLowerOnes() = runTest {
        val calls = mutableListOf<AudioQuality>()
        val result = bestOfflineCopy(AudioQuality.HI_RES_LOSSLESS) {
            calls += it
            if (it != AudioQuality.STANDARD) throw OfflineLicenseFailure()
            it
        }
        assertEquals(AudioQuality.STANDARD, result)
        assertEquals(listOf(AudioQuality.HI_RES_LOSSLESS, AudioQuality.LOSSLESS, AudioQuality.HIGH, AudioQuality.STANDARD), calls)
    }

    @Test fun networkRetryKeepsQualityAndReusesAlreadyDownloadedAudio() = runTest {
        var copies = 0
        var requests = 0
        val result = bestOfflineCopy(AudioQuality.HIGH) {
            copies++
            requireOfflineLicenses("main", null) {
                retryConnection {
                    when (++requests) {
                        1 -> throw IOException("HTTP 503")
                        2 -> throw IOException("wrapped", SocketTimeoutException())
                        else -> "saved"
                    }
                }
            }
        }
        assertEquals("saved", result.first)
        assertEquals(1, copies)
        assertEquals(3, requests)
    }

    @Test fun exhaustedNetworkRetriesDoNotMultiplyAcrossTiers() = runTest {
        var copies = 0
        var attempts = 0
        val result = runCatching {
            bestOfflineCopy(AudioQuality.HIGH) {
                copies++
                requireOfflineLicenses("main", null) {
                    retryConnection { attempts++; throw SocketTimeoutException() }
                }
            }
        }
        assertTrue(result.exceptionOrNull() is OfflineLicenseFailure)
        assertEquals(1, copies)
        assertEquals(3, attempts)
    }

    @Test fun terminalFailureNeverReplacesCloudAudioWithPartialCopy() = runTest {
        val old = folder.newFolder(saved.dirName)
        File(old, "main").writeText("original")
        val qualities = mutableListOf<AudioQuality>()
        val result = runCatching {
            stageDownload(folder.root, { dir ->
                bestOfflineCopy<OfflineTrack>(AudioQuality.HIGH) {
                    qualities += it
                    File(dir, "main").writeText("new")
                    throw OfflineLicenseFailure()
                }
            }) { fail("Unexpected commit") }
        }
        assertTrue(result.exceptionOrNull() is OfflineLicenseFailure)
        assertEquals(listOf(AudioQuality.HIGH, AudioQuality.STANDARD, AudioQuality.LOW), qualities)
        assertEquals("original", File(old, "main").readText())
        assertEquals(listOf(old), folder.root.listFiles()!!.toList())
    }

    @Test fun storageAndCancellationStopImmediately() = runTest {
        for (error in listOf(IOException("No space left"), CancellationException("stopped"))) {
            var attempts = 0
            val result = runCatching {
                bestOfflineCopy<Unit>(AudioQuality.LOSSLESS) { attempts++; throw error }
            }
            assertSame(error, result.exceptionOrNull())
            assertEquals(1, attempts)
        }
    }

    @Test fun backgroundRefusalDoesNotSuppressAnExplicitReplacement() = runTest {
        val checks = LicenseChecks()
        val calls = mutableListOf<String>()
        val periodic = async {
            checks.run(listOf(saved), 1, {
                calls += "check"
                delay(10)
                calls += "denied"
                throw OfflineLicenseFailure()
            })
        }
        val repairs = List(2) {
            async { checks.run(listOf(saved), 1, { calls += "replace" }, replaceAudio = true) }
        }
        assertEquals(1, periodic.await().failed)
        repairs.forEach { assertEquals(0, it.await().failed) }
        assertEquals(listOf("check", "denied", "replace"), calls)
    }
}
