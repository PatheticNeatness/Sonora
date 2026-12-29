package com.sonora.music

import com.sonora.music.core.AudioQualityInfo
import com.sonora.music.core.OfflineKind
import com.sonora.music.core.OfflineTrack
import com.sonora.music.core.Track
import com.sonora.music.download.DownloadIndexStore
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
