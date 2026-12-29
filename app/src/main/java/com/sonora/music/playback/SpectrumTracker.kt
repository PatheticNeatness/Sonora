package com.sonora.music.playback

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Analysis-only STFT. Pack L + iR in one transform and sum the powers of opposite
 * bins so out-of-phase material counts just as much as centered material. There is
 * no resynthesis delay, and no per-hop allocation on the audio thread.
 */
internal class SpectrumTracker(private val rate: Int) {
    private val size = when {
        rate > 96000 -> 2048
        rate > 48000 -> 1024
        else -> 512
    }
    private val mask = size - 1
    private val left = FloatArray(size)
    private val right = FloatArray(size)
    private val re = FloatArray(size)
    private val im = FloatArray(size)
    private val reverse = IntArray(size) { Integer.reverse(it) ushr (32 - Integer.numberOfTrailingZeros(size)) }
    private val cosine = FloatArray(size) { cos(2 * PI * it / size).toFloat() }
    private val sine = FloatArray(size) { sin(2 * PI * it / size).toFloat() }
    private val window = FloatArray(size) { 0.5f - 0.5f * cosine[it] }
    private var cursor = 0
    private var countdown = size
    private var lastAir = 0f
    private var floor = 0f
    private var confidence = 0f
    val bands = FloatArray(4)
    private val powers = FloatArray(4)
    var missingAir = 0f
        private set
    var hiss = 0f
        private set
    var attack = false
        private set

    fun push(l: Float, r: Float) {
        left[cursor] = l
        right[cursor] = r
        cursor = (cursor + 1) and mask
        if (--countdown != 0) return
        countdown = size / 2
        for (i in 0 until size) {
            val j = (cursor + i) and mask
            re[reverse[i]] = left[j] * window[i]
            im[reverse[i]] = right[j] * window[i]
        }
        transform()

        powers.fill(0f)
        var carrierPower = 0f
        var airPower = 0f
        var strongest = 0f
        var bins = 0
        for (k in 1 until size / 2) {
            val hz = k * rate / size
            if (hz > 18000) break
            val mirror = size - k
            val power = re[k] * re[k] + im[k] * im[k] + re[mirror] * re[mirror] + im[mirror] * im[mirror]
            val band = when {
                hz < 180 -> 0
                hz < 500 -> 1
                hz < 4500 -> 2
                else -> 3
            }
            powers[band] += power
            if (hz < 2500) continue
            if (hz < 7200) {
                carrierPower += power
            } else if (hz >= 8500) {
                airPower += power
                strongest = maxOf(strongest, power)
                bins++
            }
        }
        // Hann mean square is 3/8. Normalize for two channels.
        val scale = 1f / (0.75f * size * size)
        for (i in bands.indices) {
            val rms = sqrt(powers[i] * scale)
            bands[i] += (rms - bands[i]) * if (rms > bands[i]) 0.13f else 0.035f
        }
        val carrier = sqrt(carrierPower * scale)
        val air = sqrt(airPower * scale)
        attack = air > 2.2f * lastAir + 0.0005f
        lastAir = air
        val gate = ((carrier - 0.002f) / 0.014f).coerceIn(0f, 1f)
        val rollOff = (1f - air / (0.55f * carrier + 1e-6f)).coerceIn(0f, 1f)
        missingAir += (gate * rollOff - missingAir) * if (attack || rollOff < missingAir) 0.45f else 0.09f

        // Track the lower envelope of diffuse treble only. A narrow, quiet
        // overtone or a cymbal attack should open the band, even over hiss.
        val diffuse = bins > 8 && strongest * bins < 12f * airPower
        if (floor == 0f) floor = air
        floor += (air - floor) * if (air < floor) 0.15f else 0.006f
        val steady = diffuse && air < floor * 1.65f && air in 0.00001f..0.006f && !attack
        confidence = (confidence + if (steady) 0.025f else -0.15f).coerceIn(0f, 1f)
        hiss = if (steady) confidence * (1f - air / 0.006f) else 0f
    }

    private fun transform() {
        var length = 2
        while (length <= size) {
            val half = length / 2
            val step = size / length
            var start = 0
            while (start < size) {
                var k = 0
                for (i in start until start + half) {
                    val j = i + half
                    val real = re[j] * cosine[k] + im[j] * sine[k]
                    val imag = im[j] * cosine[k] - re[j] * sine[k]
                    re[j] = re[i] - real
                    im[j] = im[i] - imag
                    re[i] += real
                    im[i] += imag
                    k += step
                }
                start += length
            }
            length *= 2
        }
    }
}
