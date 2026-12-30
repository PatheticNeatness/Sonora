package com.sonora.music.playback

import com.sonora.music.core.AuroraTuning
import kotlin.math.abs
import kotlin.math.sqrt

internal val auroraNoiseEdges = floatArrayOf(2700f, 3550f, 4600f, 5900f, 7500f, 9600f, 12100f, 15300f, 20000f)

/**
 * Independent signal path. SpectralEngine provides measurements and additive partials only.
 * All time-varying EQ and dynamics use linked L/R envelopes to keep the image centered.
 */
internal class AuroraEngine(private val t: AuroraTuning, private val rate: Int, private val channels: Int) {
    private val strength = t.intensity * 0.01f
    private val detail = strength * t.detail / 50f
    private val noise = t.noise * 0.01f
    private val spectrum = SpectralEngine(rate, detail > 0 && rate >= 32000, aurora = true)
    private val equalizer = AuroraEqualizer(t, rate, channels)
    private val loudness = LoudnessControl(rate, channels)
    private val levelTarget = if (t.preserveVolume) 1f else 1f + 0.20f * strength
    private val smooth = 1f / (rate * 0.08f)
    private val open = 1f / (rate * 0.003f)
    private val fast = 1f / (rate * 0.0015f)
    private val slow = 1f / (rate * 0.04f)

    private fun filters(type: FilterType, hz: Double, db: Double, q: Double) =
        Array(channels) { AuroraFilter(FilterSpec(type, hz, db, q).precise(rate)!!) }

    private val body = filters(FilterType.LOW_SHELF, 108.0, 4.0, 0.71)
    private val masking = filters(FilterType.PEAKING, 295.0, -3.0, 0.9)
    private val focus = filters(FilterType.PEAKING, 1950.0, 2.8, 0.78)
    private val edge = filters(FilterType.PEAKING, 4100.0, -2.0, 1.15)
    private val punch = filters(FilterType.BANDPASS, 1600.0, 0.0, 0.48)
    private val stage = AuroraFilter(FilterSpec(FilterType.BANDPASS, 1250.0, 0.0, 0.76).precise(rate)!!)
    private val attenuation = FloatArray(spectrum.nrAttenuation.size)
    private val denoise = Array(attenuation.size) { i ->
        val low = auroraNoiseEdges[i].toDouble()
        val high = auroraNoiseEdges[i + 1].toDouble()
        val center = sqrt(low * high)
        if (center < rate * 0.45 && noise > 0f) {
            filters(FilterType.PEAKING, center, -7.0, center / (high - low))
        } else null
    }

    private var bass = 0f
    private var cut = 0f
    private var clarity = 0f
    private var soften = 0f
    private var air = 0f
    private var width = 0f
    private var midEnergy = 0f
    private var sideEnergy = 0f
    private var fastLevel = 0f
    private var slowLevel = 0f
    private val attacks = FloatArray(channels)

    fun process(samples: FloatArray, original: FloatArray, volume: Float) {
        spectrum.push(original[0], original.last(), detail, noise)
        val bands = spectrum.bands
        val total = 0.0005f + bands[0] + bands[1] + bands[2] + bands[3]
        val bassShare = bands[0] / total
        val midShare = bands[2] / total
        val bright = (bands[3] / total * 3f).coerceIn(0f, 1f)
        val clean = (1f - spectrum.noiseActivity).coerceIn(0f, 1f)
        // The media volume index is only a relative cue. It is not a calibrated SPL reading.
        val quiet = if (t.lowVolumeCompensation) ((0.65f - volume) / 0.55f).coerceIn(0f, 1f) else 0f
        val lightBass = (1.1f - 1.5f * bassShare).coerceIn(0f, 1f)
        val bassTarget = strength * t.bass / 60f * lightBass * (0.85f + 0.65f * quiet)
        bass += (bassTarget.coerceAtMost(1f) - bass) * smooth
        // Ease congestion only when low mids compete with an audible presence band.
        val masked = ((bands[1] - 0.42f * bands[2]) / total * 3.2f).coerceIn(0f, 1f)
        val voice = (midShare * 5f).coerceIn(0f, 1f)
        val focusAmount = strength * t.presence / 55f
        cut += ((masked * voice * focusAmount).coerceAtMost(1f) - cut) * smooth
        val lift = focusAmount * (1f - 0.78f * midShare) * (1f - 0.75f * bright)
        clarity += (lift.coerceAtMost(1f) - clarity) * smooth
        soften += (strength * bright * bright * (1f - 0.5f * clean) - soften) * smooth
        // The carrier itself lives above 4.5 kHz. Let the spectral roll-off and vacancy
        // tests decide which harmonics are missing instead of gating on carrier brightness.
        val harmonicTarget = if (spectrum.attack) 0f else clean
        air += (harmonicTarget - air) * if (harmonicTarget < air) open else slow

        var level = 0f
        for (ch in samples.indices) {
            attacks[ch] = punch[ch].process(original[ch])
            level = maxOf(level, abs(attacks[ch]))
        }
        fastLevel += (level - fastLevel) * fast
        slowLevel += (level - slowLevel) * slow
        val onset = ((fastLevel - slowLevel * 1.55f) / (slowLevel + 0.004f)).coerceIn(0f, 1f)
        val transient = onset * strength * t.transients / 100f * 0.55f * clean
        for (ch in samples.indices) {
            var y = samples[ch]
            y += bass * (body[ch].process(y) - y)
            y += cut * (masking[ch].process(y) - y)
            y += clarity * (focus[ch].process(y) - y)
            y += soften * (edge[ch].process(y) - y)
            samples[ch] = y
        }
        if (samples.size == 2) {
            val mid = (samples[0] + samples[1]) * 0.5f
            val side = (samples[0] - samples[1]) * 0.5f
            midEnergy += (mid * mid - midEnergy) * slow
            sideEnergy += (side * side - sideEnergy) * slow
            val coherence = ((midEnergy - sideEnergy) / (midEnergy + 1e-8f)).coerceIn(0f, 1f)
            val target = strength * t.width / 100f * 0.68f * coherence * (0.5f + 0.5f * clean)
            width += (target - width) * if (target < width) open else slow
            val delta = width * stage.process(side)
            samples[0] += delta
            samples[1] -= delta
        }

        // Measure the tonal balance before attack enhancement. A short drum hit must
        // not cause the level controller to duck the following sustained notes.
        val gain = loudness.update(original, samples, levelTarget)
        for (i in attenuation.indices) {
            val filters = denoise[i] ?: continue
            val desired = spectrum.nrAttenuation[i] * (1f - onset)
            attenuation[i] += (desired - attenuation[i]) * if (desired < attenuation[i]) open else slow
            for (ch in samples.indices) {
                val x = samples[ch]
                samples[ch] += attenuation[i] * (filters[ch].process(x) - x)
            }
        }
        for (ch in samples.indices) {
            val harmonic = if (ch == 0) spectrum.harmonicLeft else spectrum.harmonicRight
            samples[ch] = gain * (samples[ch] + attacks[ch] * transient + air * harmonic)
        }
        equalizer.process(samples)
    }
}
