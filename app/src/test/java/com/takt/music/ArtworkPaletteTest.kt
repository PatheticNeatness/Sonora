package com.takt.music

import androidx.compose.ui.graphics.luminance
import com.takt.music.ui.ArtworkColorPalette
import com.takt.music.ui.extractPaletteFromArgb
import org.junit.Assert.*
import org.junit.Test

class ArtworkPaletteTest {
    private val navy = 0xff02283e.toInt()
    private val green = 0xff00cc44.toInt()

    @Test fun smallSaturatedDetailsStayLocalOnBlueArtwork() {
        val pixels = IntArray(4096) {
            when {
                it < 40 -> green
                it < 70 -> 0xffffcc00.toInt()
                it < 90 -> -1
                it < 270 -> 0xff032c46.toInt()
                else -> navy
            }
        }
        val palette = extractPaletteFromArgb(pixels, 64)
        assertTrue(palette.base.blue > palette.base.green)
        assertTrue(palette.primary.blue > palette.primary.green)
        for (c in listOf(palette.secondary, palette.accent)) {
            assertTrue(c.blue > c.green && c.green > c.red)
        }
    }

    @Test fun transparentPixelsDoNotDiluteProminentSecondaryColors() {
        val pixels = IntArray(80) { i ->
            when {
                i % 10 < 5 -> navy
                i / 10 < 4 -> green
                else -> 0x00ffffff
            }
        }
        val palette = extractPaletteFromArgb(pixels, 10)
        assertTrue(palette.primary.blue > palette.primary.green)
        assertTrue(palette.secondary.green > palette.secondary.blue)
        assertEquals(extractPaletteFromArgb(IntArray(60) { if (it < 40) navy else green }, 10), palette)
        assertEquals(ArtworkColorPalette.Default, extractPaletteFromArgb(IntArray(10)))
    }

    @Test fun singleHueAndMonochromeCoversDoNotAcquireUnrelatedColors() {
        val single = extractPaletteFromArgb(IntArray(64) { navy })
        assertTrue(single.secondary.blue > single.secondary.green)
        assertTrue(single.accent.blue > single.accent.green)
        val gray = extractPaletteFromArgb(IntArray(64) { if (it < 30) -1 else 0xff222222.toInt() })
        for (c in listOf(gray.base, gray.primary, gray.secondary, gray.accent)) {
            assertEquals(c.red, c.green, 0.005f)
            assertEquals(c.red, c.blue, 0.005f)
        }
    }

    @Test fun brightCoversMaintainContrastAndSamplingDoesNotDropAlternateColumns() {
        val striped = extractPaletteFromArgb(IntArray(4096) { if (it % 2 == 0) -1 else green })
        assertTrue(striped.secondary.green > striped.secondary.red)
        for (c in listOf(striped.base, striped.primary, striped.secondary, striped.accent)) {
            assertTrue(1.05f / (c.luminance() + 0.05f) >= 4.5f)
        }
    }
}
