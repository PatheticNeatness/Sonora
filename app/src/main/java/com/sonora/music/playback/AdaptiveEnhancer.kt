package com.sonora.music.playback

import com.sonora.music.core.AdaptiveSound
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow

/**
 * Both modes share one spectral analysis. The restoration path is additive.
 * The full sound path shapes the result, with linked envelopes for both channels.
 */
internal class AdaptiveEnhancer(settings: AdaptiveSound, rate: Int, channels: Int) {
    private val tracker = SpectrumTracker(rate)
    private val intensity = settings.intensity / 100f
    private val detail = intensity * settings.detail / 50f
    private val noise = if (settings.reduceNoise) intensity * settings.noiseReduction / 50f else 0f
    private val restore = if (settings.mode.restore && rate >= 32000 && detail > 0f) {
        Array(channels) { Harmonics(rate) }
    } else null
    private val full = if (settings.mode.full) FullSound(rate, channels, settings) else null
    private val high = Array(channels) { Biquad(FilterSpec(FilterType.HIGH_SHELF, 8500.0, 3.0, 0.707).toCoefficients(rate)!!) }
    private val smooth = 1f / (rate * 0.035f)
    private val open = 1f / (rate * 0.0015f)
    private var treble = 0f
    private var excitation = 0f
    private var suppression = 0f

    fun process(samples: FloatArray) {
        tracker.push(samples[0], samples.last())
        val missing = tracker.missingAir
        // Ease off on already bright masters. In combined mode there is only one shelf.
        val lift = if (full != null) 0.35f + 0.65f * missing else missing * 0.5f
        val target = if (tracker.attack) 0f else detail * lift
        treble += (target - treble) * smooth
        excitation += ((if (tracker.attack) 0f else missing) - excitation) * if (tracker.attack) open else smooth
        val reduction = (noise * tracker.hiss).coerceAtMost(0.9f)
        suppression += (reduction - suppression) * if (reduction < suppression) open else smooth
        for (ch in samples.indices) {
            val x = samples[ch]
            val top = high[ch].process(x) - x
            val extra = restore?.get(ch)?.process(x) ?: 0f
            samples[ch] = x + top * (treble.coerceAtMost(1.3f) - 1.8f * suppression) +
                extra * (0.32f * detail * excitation * (1f - suppression))
        }
        full?.process(samples, tracker.bands)
    }

    /** Upsample the carrier 2x before nonlinear processing, then low-pass before decimation. */
    private class Harmonics(rate: Int) {
        private val carrier = Biquad(FilterSpec(FilterType.BANDPASS, 4200.0, 0.0, 1.1).toCoefficients(rate)!!)
        private val highPass = Biquad(FilterSpec(FilterType.HIGHPASS, 7300.0, 0.0, 0.707).toCoefficients(rate)!!)
        private var a = 0f
        private var b = 0f
        private var c = 0f
        private val history = FloatArray(16)
        private var index = 0

        private fun shape(x: Float): Float {
            val even = x * x / (abs(x) + 0.09f)
            return even * (0.65f + 0.35f * x.coerceIn(-1f, 1f))
        }

        fun process(x: Float): Float {
            val d = carrier.process(x)
            val midpoint = (9f * (b + c) - (a + d)) / 16f
            history[index] = shape(b)
            history[index + 1] = shape(midpoint)
            a = b
            b = c
            c = d
            // Symmetric 15-tap half-band FIR. Only the added harmonics are delayed.
            val i = index
            index = (i + 2) and 15
            val filtered = 0.5f * history[(i - 6) and 15] +
                0.3077f * (history[(i - 5) and 15] + history[(i - 7) and 15]) -
                0.0761f * (history[(i - 3) and 15] + history[(i - 9) and 15]) +
                0.0212f * (history[(i - 1) and 15] + history[(i - 11) and 15]) -
                0.0028f * (history[i + 1] + history[(i - 13) and 15])
            return highPass.process(filtered)
        }
    }

    private class FullSound(rate: Int, channels: Int, settings: AdaptiveSound) {
        private val amount = settings.intensity / 55f
        private val body = amount * settings.fullness / 50f
        private val vocal = amount * settings.presence / 50f
        private val width = amount * settings.width / 50f
        private val filters = Array(channels) {
            arrayOf(
                FilterSpec(FilterType.LOW_SHELF, 120.0, 1.5, 0.707),
                FilterSpec(FilterType.PEAKING, 85.0, 1.5, 1.0),
                FilterSpec(FilterType.PEAKING, 315.0, -2.0, 1.0),
                FilterSpec(FilterType.PEAKING, 2550.0, 1.5, 0.85),
            ).map { Biquad(it.toCoefficients(rate)!!) }
        }
        // Subtract adjacent low passes so the four bands sum exactly to the dry
        // input at unity. Only the gain deltas need to be added to the signal.
        private val split = floatArrayOf(160f, 500f, 4500f).map {
            (1 - exp(-2 * PI * it / rate)).toFloat()
        }.toFloatArray()
        private val low = Array(channels) { FloatArray(3) }
        private val reduction = FloatArray(4)
        private val target = FloatArray(4)
        private val threshold = floatArrayOf(0.16f, 0.11f, 0.14f, 0.075f)
        private val ratio = floatArrayOf(1.25f, 1.4f, 1.15f, 1.25f)
        private val smooth = 1f / (0.05f * rate)
        private val release = 1f / (0.18f * rate)
        private val interval = rate / 200
        private var tick = 0
        private var bass = 0f
        private var mud = 0f
        private var presence = 0f
        private var midEnergy = 0f
        private var sideEnergy = 0f
        private var widen = 0f
        private val sideAlpha = floatArrayOf(420f, 2300f, 8000f).map {
            (1 - exp(-2 * PI * it / rate)).toFloat()
        }.toFloatArray()
        private val sideLow = FloatArray(3)

        fun process(samples: FloatArray, levels: FloatArray) {
            if (--tick <= 0) {
                tick = interval
                for (i in target.indices) {
                    val above = maxOf(1f, levels[i] / threshold[i])
                    target[i] = (1f - above.pow(1f / ratio[i] - 1f)).coerceAtMost(0.20f) * amount.coerceAtMost(1f)
                }
            }
            for (i in reduction.indices) {
                val delta = target[i] - reduction[i]
                reduction[i] += delta * if (delta > 0f) smooth else release
            }
            val total = 0.001f + levels[0] + levels[1] + levels[2] + levels[3]
            val weakBass = (1f - levels[0] / total).coerceIn(0.25f, 1f)
            val muddy = ((levels[1] / total - 0.18f) * 2.4f).coerceIn(0f, 1f)
            val bright = (levels[3] / total * 3f).coerceAtMost(1f)
            bass += (body.coerceAtMost(2f) * (0.28f + 0.6f * weakBass) - bass) * smooth
            mud += (amount * muddy - mud) * smooth
            presence += (vocal.coerceAtMost(1.8f) * (0.85f - 0.55f * bright) - presence) * smooth
            for (ch in samples.indices) {
                val x = samples[ch]
                val state = low[ch]
                var previous = 0f
                var y = x
                for (i in split.indices) {
                    state[i] += split[i] * (x - state[i])
                    y -= reduction[i] * (state[i] - previous)
                    previous = state[i]
                }
                y -= reduction[3] * (x - previous)
                val f = filters[ch]
                samples[ch] = y + bass * (f[0].process(x) + f[1].process(x) - 2f * x) +
                    mud * (f[2].process(x) - x) + presence * (f[3].process(x) - x)
            }
            if (samples.size != 2 || width == 0f) return
            val mid = (samples[0] + samples[1]) * 0.5f
            val side = (samples[0] - samples[1]) * 0.5f
            midEnergy += smooth * (mid * mid - midEnergy)
            sideEnergy += smooth * (side * side - sideEnergy)
            // Back off before widening strongly decorrelated or anti-phase mixes.
            val reserve = ((midEnergy - sideEnergy) / (midEnergy + 1e-8f) * 1.6f).coerceIn(0f, 1f)
            widen += (reserve * width.coerceAtMost(1.55f) - widen) * smooth
            for (i in sideLow.indices) sideLow[i] += sideAlpha[i] * (side - sideLow[i])
            val delta = widen * (0.14f * (side - sideLow[0]) + 0.11f * (side - sideLow[1]) -
                0.06f * (side - sideLow[2]))
            samples[0] += delta
            samples[1] -= delta
        }
    }
}
