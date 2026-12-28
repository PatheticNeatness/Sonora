package com.sonora.music

import com.sonora.music.core.OfflineKind
import com.sonora.music.core.OfflineTrack
import com.sonora.music.core.Track
import com.sonora.music.download.mergeLicenseUpdate
import com.sonora.music.download.requestMissingLicenses
import com.sonora.music.playback.playbackLicenseId
import com.sonora.music.playback.stopForLicenseConnectionError
import com.sonora.music.ui.TrackDownloadState
import com.sonora.music.ui.computeDownloadState
import com.sonora.music.ui.runUiCatching
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.net.UnknownHostException

class OfflineAndCancellationTest {
    private val track = Track("i.1", "Test", "Artist", libraryId = "i.1", isLibrary = true)
    private val local = OfflineTrack(track, OfflineKind.FULL, "audio", mainFile = "audio.flac")
    private val encrypted = local.copy(mainFile = "audio.m3u8", mainPssh = "main")

    @Test
    fun localAndLicensedDownloadsSkipCatalogLookup() = runTest {
        val licensed = encrypted.copy(mainKeySetId = "saved", licenseAdamId = "i.saved")
        for (entry in listOf(local, licensed)) {
            assertFalse(entry.requiresOnlineLicense)
            val id = entry.playbackLicenseId(track) { _, _, _ -> error("Unexpected catalog lookup") }
            assertEquals(entry.licenseAdamId ?: track.streamableId, id)
            assertEquals(TrackDownloadState.OFFLINE_FULL, computeDownloadState(track, listOf(entry), emptyMap()))
        }
    }

    @Test
    fun unlicensedDownloadKeepsOnlineCheckAndIsMarkedAsSaved() = runTest {
        val id = encrypted.playbackLicenseId(track) { requested, savedId, library ->
            assertEquals(track, requested)
            assertEquals(track.libraryId, savedId)
            assertTrue(library)
            "123"
        }
        assertEquals("123", id)
        val state = computeDownloadState(track, mapOf(track.stableKey to encrypted), emptyMap())
        assertEquals(TrackDownloadState.NEEDS_CONNECTION, state)
        assertEquals(state, computeDownloadState(track, listOf(encrypted), emptyMap()))
        assertTrue(state.isSaved)
        assertTrue(state.hasFullDownload)
        assertTrue(encrypted.copy(mainKeySetId = " ").requiresOnlineLicense)
        assertEquals(TrackDownloadState.OFFLINE_PREVIEW,
            computeDownloadState(track, listOf(local.copy(kind = OfflineKind.PREVIEW)), emptyMap()))
    }

    @Test
    fun introOnlyRequiresLicenseWhenPresentAndProtected() {
        val licensed = encrypted.copy(mainKeySetId = "saved", introPssh = "intro")
        assertFalse(licensed.requiresOnlineLicense)
        val split = licensed.copy(introFile = "intro.m3u8")
        assertTrue(split.requiresOnlineLicense)
        assertFalse(split.copy(introKeySetId = "saved-intro").requiresOnlineLicense)
    }

    @Test
    fun licenseRetryPreservesMetadataAndClearsCloudAndLegacyNote() = runTest {
        val notice = "Full audio saved locally · brief license check needed on play"
        val saved = encrypted.copy(note = "AAC · $notice", hasLyrics = true)
        val edited = saved.copy(artworkUri = "file:///new.jpg")
        var index = listOf(edited, local.copy(dirName = "another"))
        saved.requestMissingLicenses({ assertEquals("main", it); "persisted" }) {
            index = index.mergeLicenseUpdate(it)
        }
        assertEquals(edited.copy(mainKeySetId = "persisted", note = "AAC"), index.first())
        assertEquals("another", index.last().dirName)
        assertEquals(TrackDownloadState.OFFLINE_FULL, computeDownloadState(track, index, emptyMap()))
    }

    @Test
    fun failedIntroRetryKeepsMainLicenseAndNextRetryOnlyRequestsIntro() = runTest {
        var entry = encrypted.copy(introFile = "intro.m3u8", introPssh = "intro")
        val attempts = mutableListOf<String>()
        val first = runCatching {
            entry.requestMissingLicenses({
                attempts += it
                if (it == "intro") throw IOException("offline license unavailable")
                "main-id"
            }) { entry = it }
        }
        assertTrue(first.exceptionOrNull() is IOException)
        assertEquals("main-id", entry.mainKeySetId)
        assertTrue(entry.requiresOnlineLicense)
        entry.requestMissingLicenses({ attempts += it; "intro-id" }) { entry = it }
        assertEquals(listOf("main", "intro", "intro"), attempts)
        assertEquals("main-id", entry.mainKeySetId)
        assertEquals("intro-id", entry.introKeySetId)
        assertFalse(entry.requiresOnlineLicense)
    }

    @Test
    fun failedMainLicenseDoesNotAlterSavedEntryOrAttemptIntro() = runTest {
        val saved = encrypted.copy(introFile = "intro.m3u8", introPssh = "intro")
        val denied = IOException("refused")
        val result = runCatching {
            saved.requestMissingLicenses({ assertEquals("main", it); throw denied }) { fail("Unexpected write") }
        }
        assertSame(denied, result.exceptionOrNull())
    }

    @Test
    fun staleRetryCannotOverwriteAReplacementOrResurrectARemovedTrack() {
        val licensed = encrypted.copy(mainKeySetId = "persisted")
        val replacement = encrypted.copy(dirName = "replacement")
        for (index in listOf(emptyList(), listOf(replacement))) {
            assertThrows(IOException::class.java) { index.mergeLicenseUpdate(licensed) }
        }
    }

    @Test
    fun previewsAndOfflineReadyEntriesDoNotRequestLicenses() = runTest {
        for (entry in listOf(local, encrypted.copy(kind = OfflineKind.PREVIEW), encrypted.copy(mainKeySetId = "ok"))) {
            entry.requestMissingLicenses({ error("Unexpected license request") }) { fail("Unexpected write") }
        }
    }

    @Test
    fun offlineDrmDnsErrorsDoNotTriggerStreamingEvenWithAnActiveNetwork() {
        val dns = IOException("Playback failed", UnknownHostException("test.invalid"))
        assertTrue(stopForLicenseConnectionError(true, dns, online = true))
        assertTrue(stopForLicenseConnectionError(true, IOException("android_getaddrinfo failed: EAI_NODATA"), true))
        assertTrue(stopForLicenseConnectionError(true, IOException(), online = false))
        assertFalse(stopForLicenseConnectionError(true, IOException("License denied"), online = true))
        assertFalse(stopForLicenseConnectionError(false, IOException("Decoder error"), online = true))
    }

    @Test
    fun leavingCompositionDoesNotReportFailureOrPublishStaleResults() = runTest {
        var updates = 0
        for (outcome in listOf("cancel", "io", "cached")) {
            val job = launch(start = CoroutineStart.UNDISPATCHED) {
                runUiCatching {
                    try {
                        awaitCancellation()
                    } catch (cancel: CancellationException) {
                        when (outcome) {
                            "io" -> throw IOException("Request closed")
                            "cached" -> "stale"
                            else -> throw cancel
                        }
                    }
                }.onFailure { updates++ }.onSuccess { updates++ }
            }
            job.cancelAndJoin()
        }
        assertEquals(0, updates)
    }

    @Test
    fun explicitCancellationPropagatesWhileRealErrorsAreReported() = runTest {
        val cancel = CancellationException("screen left")
        try {
            runUiCatching<Unit> { throw cancel }
            fail("Cancellation was swallowed")
        } catch (actual: CancellationException) {
            assertSame(cancel, actual)
        }
        val failure = IOException("Could not load playlist")
        assertSame(failure, runUiCatching<Unit> { throw failure }.exceptionOrNull())
        assertEquals("fresh", runUiCatching { "fresh" }.getOrThrow())
    }
}
