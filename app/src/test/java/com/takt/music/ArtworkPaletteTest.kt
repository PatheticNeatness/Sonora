package com.takt.music

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.takt.music.ui.BarTones
import com.takt.music.ui.ArtworkColorPalette
import com.takt.music.ui.BarFlow
import com.takt.music.ui.playerLightPosition
import com.takt.music.ui.artworkHighlight
import com.takt.music.ui.BarCloud
import com.takt.music.ui.extractPaletteFromArgb
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class ArtworkPaletteTest {
    private val navy = 0xff02283e.toInt()
    private val green = 0xff00cc44.toInt()

    @Test fun barGlowsStayCloseInLightnessAcrossThemesAndCovers() {
        fun light(c: Color) = c.convert(ColorSpaces.Oklab).red
        for (main in listOf(navy, green, -1, 0xff000000.toInt(), 0xffffcc00.toInt())) {
            val p = extractPaletteFromArgb(IntArray(100) {
                when {
                    it < 70 -> main
                    it < 90 -> 0xffef3142.toInt()
                    else -> 0xff0044cc.toInt()
                }
            })
            for (container in listOf(Color.Black, Color.White)) {
                for (tint in listOf(0.25f, 0.54f, 0.75f, 1f)) {
                    val tones = BarTones(container, p.base, p.primary, p.secondary, p.accent, tint)
                    val floor = light(tones.surface)
                    for (color in listOf(tones.glow, tones.secondaryGlow, tones.accentGlow)) {
                        assertTrue(abs(light(color) - floor) <= 0.11f)
                    }
                    assertTrue(light(tones.glow) - floor > 0.055f)
                }
            }
        }
    }

    @Test fun navyBarsReduceThePreviousSpotlightRangeWithoutLosingBlue() {
        fun light(c: Color) = c.convert(ColorSpaces.Oklab).red
        val p = extractPaletteFromArgb(IntArray(64) { navy })
        val previous = light(artworkHighlight(p.primary)) - light(lerp(p.base, p.primary, 0.16f))
        val tones = BarTones(Color.Black, p.base, p.primary, p.secondary, p.accent, 1f)
        assertTrue(light(tones.glow) - light(tones.surface) < previous * 0.4f)
        for (c in listOf(tones.surface, tones.glow)) {
            assertTrue(c.blue > c.green && c.green > c.red)
        }
    }

    @Test fun cloudMotionKeepsItsPaceAndHasNoSeamsAtCycleBoundaries() {
        val turn = (2 * PI).toFloat()
        val p = extractPaletteFromArgb(IntArray(100) { if (it < 70) navy else green })
        val tones = BarTones(Color.Black, p.base, p.primary, p.secondary, p.accent, 1f)
        val cloud = BarCloud()
        val starts = mutableSetOf<Int>()
        repeat(24) { seed ->
            val flow = BarFlow(Random(seed))
            assertTrue(flow.lightMs in 10800..13600)
            fun frame(a: Float, b: Float, c: Float): IntArray {
                cloud.render(tones, p.secondField, p.accentField, flow.light(a,b,c), flow.pool(b,c), flow.tilt(c))
                return cloud.pixels.copyOf()
            }
            val start = frame(0f,0f,0f)
            starts += start.contentHashCode()
            for (end in listOf(frame(turn,0f,0f), frame(0f,turn,0f), frame(0f,0f,turn))) {
                assertTrue(start.indices.all { i ->
                    (0..16 step 8).all { shift ->
                        abs(((end[i] ushr shift) and 255) - ((start[i] ushr shift) and 255)) <= 1
                    }
                })
            }
            assertFalse(start.contentEquals(frame(turn, turn * flow.lightMs / flow.poolMs, turn * flow.lightMs / flow.tiltMs)))
        }
        assertTrue(starts.size > 20)
    }

    @Test fun fullscreenHighlightsTraverseTheHeaderAndControlsOutsideTheCover() {
        for (lower in listOf(false, true)) {
            val points = (0..360).map {
                val angle = (it * PI / 180).toFloat()
                playerLightPosition(angle, angle, lower)
            }
            val band = if (lower) 0.63f..0.87f else 0.02f..0.16f
            assertTrue(points.all { it.y in band && it.x in 0f..1f })
            assertTrue(points.maxOf { it.x } - points.minOf { it.x } > 0.87f)
        }
    }

    @Test fun cloudsChangeLocallyAcrossBothAxesEvenWithoutAccentColors() {
        for (color in listOf(navy, 0xff888888.toInt(), -1)) {
            val p = extractPaletteFromArgb(IntArray(64) { color })
            val tones = BarTones(Color.Black, p.base, p.primary, p.secondary, p.accent, 1f)
            val cloud = BarCloud()
            cloud.render(tones, p.secondField, p.accentField, 0f, 0f, 0f)
            val before = cloud.pixels.copyOf()
            cloud.render(tones, p.secondField, p.accentField, 1.8f, 1.2f, 0.9f)
            val changes = before.indices.map { (cloud.pixels[it] and 255) - (before[it] and 255) }
            assertTrue(changes.any { it > 5 } && changes.any { it < -5 })
            val bottom = (BarCloud.HEIGHT - 1) * BarCloud.WIDTH
            assertTrue((0 until BarCloud.WIDTH).count { abs(changes[it] - changes[bottom + it]) > 4 } > 12)
            assertTrue(cloud.pixels.all { it ushr 24 == 255 })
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
