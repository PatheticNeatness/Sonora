package com.takt.music.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
import kotlin.math.roundToInt
import kotlin.math.sqrt

private class Cluster {
    var count = 0
    var l = 0f
    var a = 0f
    var b = 0f

    fun add(light: Float, greenRed: Float, blueYellow: Float, n: Int = 1) {
        count += n
        val fraction = n.toFloat() / count
        l += (light - l) * fraction
        a += (greenRed - a) * fraction
        b += (blueYellow - b) * fraction
    }

    fun distance(other: Cluster): Float {
        val dl = l - other.l
        val da = a - other.a
        val db = b - other.b
        return dl * dl + da * da + db * db
    }

    // Scale chroma down with lightness. Raising dark tones must never magnify JPEG color noise.
    fun tone(light: Float): Color {
        val scale = (light / l.coerceAtLeast(0.001f)).coerceAtMost(1f)
        val color = Color(light, a * scale, b * scale, 1f, ColorSpaces.Oklab).convert(ColorSpaces.Srgb)
        // Leave contrast headroom for animated highlights and white player controls.
        val gain = sqrt(0.15f / color.luminance().coerceAtLeast(0.15f))
        return Color(color.red * gain, color.green * gain, color.blue * gain)
    }
}

fun extractPaletteFromArgb(pixels: IntArray, width: Int = sqrt(pixels.size.toDouble()).toInt()): ArtworkColorPalette {
    if (pixels.isEmpty()) return ArtworkColorPalette.Default
    require(width > 0)
    val height = (pixels.size - 1) / width + 1
    val bins = mutableMapOf<Int, Cluster>()
    var total = 0
    // Stratify both axes for unexpectedly large bitmaps. A linear stride can skip entire columns.
    val rows = minOf(height, 96)
    val columns = minOf(width, 96)
    for (row in 0 until rows) {
        val y = ((row + 0.5) * height / rows).toInt()
        for (col in 0 until columns) {
            val x = ((col + 0.5) * width / columns).toInt()
            val pixel = pixels.getOrNull(y * width + x) ?: continue
            if (pixel ushr 24 < 128) continue
            val lab = Color(pixel).convert(ColorSpaces.Oklab)
            val l = lab.red
            val a = lab.green
            val b = lab.blue
            val key = ((l * 20).roundToInt() shl 16) or
                (((a + 0.5f) * 20).roundToInt() shl 8) or ((b + 0.5f) * 20).roundToInt()
            bins.getOrPut(key) { Cluster() }.add(l, a, b)
            total++
        }
    }
    if (total == 0) return ArtworkColorPalette.Default

    // Merge neighboring OKLab cells across quantization boundaries, largest populations first.
    val groups = mutableListOf<Cluster>()
    for (cell in bins.values.sortedByDescending { it.count }) {
        val near = groups.minByOrNull { it.distance(cell) }
        if (near != null && near.distance(cell) < 0.10f * 0.10f) {
            near.add(cell.l, cell.a, cell.b, cell.count)
        } else {
            groups.add(cell)
        }
    }
    groups.sortByDescending { it.count }
    val main = groups.first()
    val light = main.l.coerceIn(0.32f, 0.49f)

    // The original animation gives each color a large area. Blend small details
    // into shades of the dominant hue before handing the palette to the renderer.
    fun supportingTone(index: Int, fallbackLight: Float, low: Float, high: Float): Color {
        val fallback = main.tone(fallbackLight)
        val cluster = groups.getOrNull(index) ?: return fallback
        val strength = sqrt((cluster.count / (0.30f * total)).coerceAtMost(1f))
        return lerp(fallback, cluster.tone(cluster.l.coerceIn(low, high)), strength)
    }

    return ArtworkColorPalette(
        base = main.tone(0.12f + main.l * 0.08f),
        primary = main.tone(light),
        secondary = supportingTone(1, light * 0.78f, 0.26f, 0.48f),
        accent = supportingTone(2, light + 0.04f, 0.34f, 0.51f),
    )
}
