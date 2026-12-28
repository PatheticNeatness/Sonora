package com.sonora.music

import com.sonora.music.api.AppleAttributes
import com.sonora.music.api.ApplePlayParams
import com.sonora.music.api.AppleResource
import com.sonora.music.core.OfflineKind
import com.sonora.music.core.OfflineTrack
import com.sonora.music.core.downloadFor
import com.sonora.music.core.downloadIndex
import com.sonora.music.data.toTrack
import com.sonora.music.download.DownloadProgress
import com.sonora.music.download.DownloadStatus
import com.sonora.music.download.planDownloads
import com.sonora.music.download.preserveExtras
import com.sonora.music.download.recoverDownloads
import com.sonora.music.download.stageDownload
import com.sonora.music.playback.savedPreview
import com.sonora.music.ui.TrackDownloadState
import com.sonora.music.ui.collectionDownloads
import com.sonora.music.ui.computeDownloadState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class DownloadReliabilityTest {
    @get:Rule val folder = TemporaryFolder()

    private val attrs = AppleAttributes(name = "Song", artistName = "Artist")
    private val resource = AppleResource("i.saved", "library-songs", attrs)
    private val original = resource.toTrack("us", libraryScope = 1)!!
    private val matched = resource.copy(
        attributes = attrs.copy(playParams = ApplePlayParams(catalogId = "12345")),
    ).toTrack("us", libraryScope = 1)!!
    private val preview = OfflineTrack(original, OfflineKind.PREVIEW, "original", "preview.m4a")

    @Test fun lookupSurvivesCatalogMetadataAppearingOrDisappearing() {
        for ((saved, query) in listOf(original to matched, matched to original)) {
            val entry = OfflineTrack(saved, OfflineKind.FULL, "music", "file.mp3")
            val list = listOf(entry)
            assertSame(entry, list.downloadIndex().downloadFor(query))
            assertEquals(TrackDownloadState.OFFLINE_FULL, computeDownloadState(query, list, emptyMap()))
            assertEquals(TrackDownloadState.OFFLINE_FULL, computeDownloadState(query, list.downloadIndex(), emptyMap()))
        }
        assertTrue(original.copy(libraryScope = null).matches(matched))
        assertFalse(original.copy(libraryScope = 2).matches(matched))
        assertFalse(matched.copy(catalogId = "54321").matches(matched))
        assertFalse(original.copy(libraryId = "i.other").matches(matched))
    }

    @Test fun bulkAndSingleUpgradesShareIdentityAndNeverQueueAFullCopyTwice() {
        val entries = listOf(preview).downloadIndex()
        val plan = planDownloads(listOf(original, matched, original), entries, emptyMap())
        assertEquals(1, plan.queued.size)
        assertSame(preview, entries.downloadFor(matched))
        assertTrue(planDownloads(listOf(matched), entries, plan.queued).queued.isEmpty())
        val full = listOf(preview.copy(kind = OfflineKind.FULL)).downloadIndex()
        assertTrue(planDownloads(listOf(matched), full, emptyMap()).queued.isEmpty())
        val failed = plan.queued.mapValues { it.value.copy(status = DownloadStatus.FAILED) }
        val retry = planDownloads(listOf(matched), entries, failed)
        assertEquals(setOf(original.stableKey), retry.retried)
        assertEquals(setOf(matched.stableKey), retry.queued.keys)
    }

    @Test fun previewIsRemovableButNeverCountsAsFull() {
        val tracks = listOf(matched)
        val index = listOf(preview).downloadIndex()
        val totals = collectionDownloads(tracks, index, emptyMap())
        assertEquals(1, totals.saved)
        assertFalse(totals.allFull)
        val pending = mapOf(original.stableKey to DownloadProgress(original.stableKey, original, DownloadStatus.QUEUED))
        assertEquals(1, collectionDownloads(tracks, index, pending).inProgress)
        assertEquals(TrackDownloadState.QUEUED, computeDownloadState(matched, index, pending))
        val full = listOf(preview.copy(kind = OfflineKind.FULL)).downloadIndex()
        assertTrue(collectionDownloads(tracks, full, emptyMap()).allFull)
    }

    @Test fun failedOrCancelledUpgradeKeepsPreviousDirectoryAndIndex() = runBlocking {
        val old = folder.newFolder(preview.dirName)
        val file = File(old, "preview.m4a").apply { writeText("saved") }
        var index = preview
        for (error in listOf(IOException(), CancellationException())) {
            val result = runCatching {
                stageDownload(folder.root, { dir ->
                    File(dir, "partial").writeText("incomplete")
                    throw error
                }) { index = it }
            }
            assertSame(error, result.exceptionOrNull())
            assertSame(preview, index)
            assertEquals("saved", file.readText())
            assertEquals(listOf(old), folder.root.listFiles()!!.toList())
        }
    }

    @Test fun failedIndexCommitAndEmptyReplacementDiscardOnlyStaging() = runBlocking {
        val old = folder.newFolder(preview.dirName)
        for (contents in listOf("", "complete")) {
            var attempted = false
            val result = runCatching {
                stageDownload(folder.root, { dir ->
                    File(dir, "main").writeText(contents)
                    OfflineTrack(matched, OfflineKind.FULL, dir.name, "main")
                }) {
                    attempted = true
                    throw IOException("index unavailable")
                }
            }
            assertTrue(result.exceptionOrNull() is IOException)
            assertEquals(contents.isNotEmpty(), attempted)
            assertEquals(listOf(old), folder.root.listFiles()!!.toList())
        }
    }

    @Test fun successfulUpgradeCanKeepCustomArtworkAndMissingExtras() = runBlocking {
        val old = folder.newFolder(preview.dirName)
        val cover = File(old, "cover.jpg").apply { writeText("custom") }
        File(old, "lyrics.json").writeText("saved")
        File(old, "credits.json").writeText("old")
        var index = preview
        stageDownload(folder.root, { dir ->
            File(dir, "main").writeText("complete")
            File(dir, "credits.json").writeText("new")
            OfflineTrack(matched, OfflineKind.FULL, dir.name, "main")
        }) {
            val dir = File(folder.root, it.dirName)
            assertEquals("custom", preserveExtras(old, dir, cover)?.readText())
            index = it
        }
        val dir = File(folder.root, index.dirName)
        assertNotEquals(old, dir)
        assertEquals("new", File(dir, "credits.json").readText())
        assertEquals("saved", File(dir, "lyrics.json").readText())
    }

    @Test fun startupCleansInterruptedTransfersAndPreservesCommittedAudio() {
        val partial = folder.newFolder("audio_100")
        val marker = folder.newFile(".pending_audio_100")
        File(partial, "main").writeText("incomplete")
        val committed = folder.newFolder("audio_101")
        val staleMarker = folder.newFile(".pending_audio_101")
        val audio = File(committed, "main").apply { writeText("saved") }
        val legacy = folder.newFolder("audio_102")
        File(legacy, "preview.m4a.part").writeText("partial")
        val other = folder.newFolder("audio_103")
        val unrelated = folder.newFolder("local")
        File(unrelated, "test.part").writeText("private")
        repeat(2) { recoverDownloads(folder.root, setOf(committed.name)) }
        assertFalse(partial.exists())
        assertFalse(marker.exists())
        assertFalse(legacy.exists())
        assertFalse(staleMarker.exists())
        assertEquals("saved", audio.readText())
        assertTrue(other.exists())
        assertTrue(unrelated.exists())
    }

    @Test fun unknownIndexPreventsDestructiveRecovery() {
        val dir = folder.newFolder("audio_200")
        val marker = folder.newFile(".pending_audio_200")
        val audio = File(dir, "main").apply { writeText("saved") }
        recoverDownloads(folder.root, null)
        assertTrue(marker.isFile)
        assertEquals("saved", audio.readText())
    }

    @Test fun stagingMarkerSurvivesFormatRetryAndClearsAfterCommit() = runBlocking {
        stageDownload(folder.root, { dir ->
            assertTrue(File(folder.root, ".pending_" + dir.name).isFile)
            assertTrue(dir.delete())
            assertTrue(dir.mkdir())
            File(dir, "main").writeText("complete")
            OfflineTrack(matched, OfflineKind.FULL, dir.name, "main")
        }) { entry ->
            assertTrue(File(folder.root, ".pending_" + entry.dirName).isFile)
        }
        assertTrue(folder.root.listFiles()!!.single().isDirectory)
    }

    @Test fun playerCanUseLocalPreviewWithNoRemoteUrl() {
        val file = folder.newFile("preview")
        assertNull(savedPreview(preview) { file })
        file.writeText("local")
        assertNull(original.previewUrl)
        assertEquals(file, savedPreview(preview) { file })
        assertNull(savedPreview(preview.copy(kind = OfflineKind.FULL)) { file })
        assertNull(savedPreview(preview) { null })
    }
}
