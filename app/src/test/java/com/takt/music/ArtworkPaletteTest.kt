package com.takt.music

import androidx.compose.ui.graphics.luminance
import com.takt.music.ui.ArtworkColorPalette
import com.takt.music.ui.artworkHighlight
import com.takt.music.ui.barLightCenter
import com.takt.music.ui.extractPaletteFromArgb
import kotlin.math.PI
import org.junit.Assert.*
import org.junit.Test

class ArtworkPaletteTest {
    private val navy = 0xff02283e.toInt()
    private val green = 0xff00cc44.toInt()

    @Test fun barSweepCrossesMostOfTheBarEvenWithoutAccentColors() {
        for (color in listOf(navy, 0xff888888.toInt(), -1)) {
            val palette = extractPaletteFromArgb(IntArray(64) { color })
            val points = (0..64).map { barLightCenter((it * PI / 32).toFloat(), palette.motion) }
            assertTrue(points.all { it in 0f..1f })
            assertTrue(points.max() - points.min() >= 0.69f)
            assertEquals(points.first(), points.last(), 0.0001f)
        }
    }

    @Test fun movingHighlightStaysBlueOnNavyAndReadableOnBrightCovers() {
        for (color in listOf(navy, green, -1, 0xff000000.toInt(), 0xffffcc00.toInt())) {
            val palette = extractPaletteFromArgb(IntArray(64) { color })
            val highlight = artworkHighlight(palette.primary)
            assertTrue(highlight.luminance() - palette.base.luminance() > 0.07f)
            assertTrue(1.05f / (highlight.luminance() + 0.05f) >= 4.5f)
            if (color == navy) assertTrue(highlight.blue > highlight.green && highlight.green > highlight.red)
        }
    }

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
        assertTrue(palette.mainField.coverage > 0.97f)
        assertEquals(40f / pixels.size, palette.secondField.coverage, 0.0001f)
        assertTrue(palette.secondField.radiusScale < 0.35f)
        assertTrue(palette.secondField.influence < 0.2f)
        assertTrue(palette.accentField.influence < palette.secondField.influence)
    }

    @Test fun positionsFollowBothAxesAndIgnoreTransparentPixels() {
        val pixels = IntArray(80) { i ->
            when {
                i % 10 < 5 -> navy
                i / 10 < 4 -> green
                else -> 0x00ffffff
            }
        }
        val palette = extractPaletteFromArgb(pixels, 10)
        assertEquals(2f / 3, palette.mainField.coverage, 0.001f)
        assertEquals(0.25f, palette.mainField.center.x, 0.001f)
        assertEquals(0.75f, palette.secondField.center.x, 0.001f)
        assertEquals(0.25f, palette.secondField.center.y, 0.001f)
        assertEquals(0f, palette.accentField.influence, 0f)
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
        val split = extractPaletteFromArgb(IntArray(64) { if (it < 30) green else navy })
        assertTrue(split.motion > gray.motion)
        assertTrue(split.secondField.radiusScale > 0.95f)
    }

    @Test fun brightCoversMaintainContrastAndSamplingDoesNotDropAlternateColumns() {
        val striped = extractPaletteFromArgb(IntArray(4096) { if (it % 2 == 0) -1 else green })
        assertEquals(0.5f, striped.secondField.coverage, 0.001f)
        for (c in listOf(striped.base, striped.primary, striped.secondary, striped.accent)) {
            assertTrue(1.05f / (c.luminance() + 0.05f) >= 4.5f)
        }
    }
}
