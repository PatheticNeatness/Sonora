package com.takt.music.ui

import androidx.compose.ui.graphics.toArgb
import kotlin.math.cos
import kotlin.math.sin

/**
 * A small filtered texture for the floating bars. Blend stationary, warped patterns
 * in quadrature so colors bloom and dissolve without translating the whole image.
 * All spatial trigonometry runs once per bar, outside the draw loop.
 */
internal class BarCloud {
    companion object {
        const val WIDTH = 64
        const val HEIGHT = 16
    }

    val pixels = IntArray(WIDTH * HEIGHT)
    private val shapes = Array(6) { FloatArray(pixels.size) }

    init {
        for (i in pixels.indices) {
            val x = (i % WIDTH + 0.5f) / WIDTH
            val y = (i / WIDTH + 0.5f) / HEIGHT
            val u = x * 8f + 0.85f * sin(y * 3f + x * 6f) + 0.38f * cos(x * 13f - y * 4f)
            val v = y * 2.8f + 0.92f * cos(x * 8f - y) + 0.32f * sin(x * 17f + y * 5f)
            shapes[0][i] = sin(u + v * 0.65f)
            shapes[1][i] = cos(v - u * 0.72f)
            shapes[2][i] = cos(u * 1.31f + sin(v))
            shapes[3][i] = sin(v * 1.27f + 0.56f * u)
            shapes[4][i] = sin(u * 1.94f - v * 0.8f)
            shapes[5][i] = cos(v * 1.85f + u * 1.47f)
        }
    }

    fun render(tones: BarTones, second: ArtworkField, third: ArtworkField, a: Float, b: Float, c: Float) {
        val sa = sin(a)
        val ca = cos(a)
        val sb = sin(b)
        val cb = cos(b)
        val sc = sin(c)
        val cc = cos(c)
        val base = tones.surface.toArgb()
        val glow = tones.glow.toArgb()
        val secondary = tones.secondaryGlow.toArgb()
        val accent = tones.accentGlow.toArgb()
        val secondaryWeight = second.influence * 0.82f
        val accentWeight = third.influence * 0.70f
        for (i in pixels.indices) {
            val broad = shapes[0][i] * sa + shapes[1][i] * ca
            val medium = shapes[2][i] * sb + shapes[3][i] * cb
            val fine = shapes[4][i] * sc + shapes[5][i] * cc
            val x = (i % WIDTH + 0.5f) / WIDTH
            val light = smooth(0.48f + 0.28f * broad + 0.18f * medium + 0.09f * fine)
            val cool = smooth(0.26f + 0.47f * medium - 0.20f * broad + 0.14f * fine)
            val warm = smooth(0.18f + 0.33f * fine - 0.34f * medium + 0.16f * broad)
            val body = mix(base, glow, light)
            val mist = mix(body, secondary, cool * secondaryWeight * proximity(x, second))
            pixels[i] = mix(mist, accent, warm * accentWeight * proximity(x, third))
        }
    }

    private fun proximity(x: Float, field: ArtworkField): Float {
        val dx = (x - field.center.x) / field.radiusScale
        return 1f / (1f + 3f * dx * dx)
    }

    private fun smooth(value: Float): Float {
        val t = value.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    // Opaque sRGB endpoints have already been matched in OKLab by BarTones.
    private fun mix(from: Int, to: Int, fraction: Float): Int {
        val t = (fraction * 256f + 0.5f).toInt()
        val rb = ((from and 0xff00ff) * (256 - t) + (to and 0xff00ff) * t + 0x800080) ushr 8
        val g = ((from and 0xff00) * (256 - t) + (to and 0xff00) * t + 0x8000) ushr 8
        return 0xff000000.toInt() or (rb and 0xff00ff) or (g and 0xff00)
    }
}
