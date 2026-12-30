package com.sonora.music

import com.sonora.music.core.AudioQualityInfo
import com.sonora.music.core.OfflineKind
import com.sonora.music.core.OfflineTrack
import com.sonora.music.core.Track
import com.sonora.music.download.DownloadIndexStore
import com.sonora.music.download.commitRestore
import kotlinx.coroutines.flow.MutableStateFlow
import com.sonora.music.download.isQualityUpgrade
import java.io.IOException
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DownloadIndexStoreTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun damagedPrimaryRestoresLatestMirrorAcrossRestart() {
        val file = folder.root.resolve("downloads.json")
        val store = DownloadIndexStore(file)
        assertTrue(store.load().isEmpty())
        val entry = OfflineTrack(Track("123", "Song", "Artist"), OfflineKind.FULL, "audio_1", "song")
        store.save(listOf(entry))
        file.writeText("[{")
        assertEquals(listOf(entry), DownloadIndexStore(file).load())
        assertEquals(listOf(entry), DownloadIndexStore(file).load())
        assertTrue(folder.root.listFiles()!!.any { it.name.contains("damaged") && it.readText() == "[{" })
    }

    @Test fun failedRestoreKeepsOldIndexAndFilesUntilRetry() {
        val file = folder.root.resolve("downloads.json")
        val store = DownloadIndexStore(file)
        store.load()
        val old = OfflineTrack(Track("123", "Song", "Artist"), OfflineKind.PREVIEW, "old", "song")
        val original = folder.newFolder("old").resolve("song").apply { writeText("original") }
        val visible = MutableStateFlow(listOf(old))
        store.save(visible.value)
        val updated = listOf(old.copy(kind = OfflineKind.FULL, dirName = "new"))
        folder.newFolder("new").resolve("song").writeText("replacement")
        // Block creation of the temporary file during the atomic index write.
        folder.newFolder("downloads.json.tmp")
        assertThrows(IOException::class.java) {
            store.commitRestore(updated, visible).forEach { folder.root.resolve(it).deleteRecursively() }
        }
        assertEquals(listOf(old), visible.value)
        assertEquals(listOf(old), DownloadIndexStore(file).load())
        assertEquals("original", original.readText())
        assertEquals(setOf("old"), store.commitRestore(updated, visible))
        assertEquals(updated, visible.value)
        assertEquals(updated, DownloadIndexStore(file).load())
    }

    @Test fun unreadableIndexBlocksWritesUntilValidRetry() {
        val file = folder.newFile("downloads.json")
        file.writeText("damaged")
        val store = DownloadIndexStore(file)
        assertThrows(IOException::class.java) { store.load() }
        assertThrows(IOException::class.java) { store.save(emptyList()) }
        assertEquals("damaged", file.readText())
        file.writeText("[]")
        store.load()
        store.save(emptyList())
    }

    @Test fun onlyReplaceWithDemonstrablyBetterCopy() {
        val low = AudioQualityInfo(bitrateKbps = 128)
        val high = AudioQualityInfo(bitrateKbps = 256)
        val lossless = AudioQualityInfo(isLossless = true, bitDepth = 24, sampleRateHz = 48000)
        assertTrue(isQualityUpgrade(low, high))
        assertTrue(isQualityUpgrade(high, lossless))
        assertFalse(isQualityUpgrade(high, low))
        assertFalse(isQualityUpgrade(high, high))
        assertFalse(isQualityUpgrade(lossless, high))
        assertFalse(isQualityUpgrade(lossless, lossless.copy(bitDepth = 16, sampleRateHz = 96000)))
        assertFalse(isQualityUpgrade(lossless, null))
    }
}
