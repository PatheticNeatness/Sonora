package com.sonora.music.playback

import com.sonora.music.core.AuroraTuning
import kotlin.math.*

/** Aurora 2 only. The stereo matrix preserves L + R and never synthesizes sides from mono. */
internal class AuroraStage(private val t: AuroraTuning, private val rate: Int, private val channels: Int) {
    private fun band(hz: Double, q: Double) =
        AuroraFilter(FilterSpec(FilterType.BANDPASS, hz, 0.0, q).precise(rate)!!)
    private fun bell(hz: Double, db: Double, q: Double) =
        Array(channels) { AuroraFilter(FilterSpec(FilterType.PEAKING, hz, db, q).precise(rate)!!) }

    private val detectors = arrayOf(95.0, 300.0, 670.0, 1700.0, 3600.0, 6700.0).map { hz ->
        Array(channels) { band(hz, 1.15) }
    }
    private val power = FloatArray(detectors.size)
    private val low = bell(115.0, -1.6, 1.0)
    private val box = bell(630.0, -2.0, 1.2)
    private val vocal = bell(2100.0, 1.5, 1.0)
    private val harsh = bell(3950.0, -2.2, 1.4)
    private val ess = bell(6700.0, -6.0, 1.15)
    private val sideLow = band(430.0, 1.2)
    private val sideMid = band(1350.0, 1.05)
    private val sideHigh = band(3700.0, 1.3)
    private val bassFilter = band(58.0, 1.35)
    private val overtone = band(130.0, 1.2)
    private val cross = band(500.0, 0.6)
    private val shape = 1f / (rate * 0.065f)
    private var midEnergy = 0f
    private var sideEnergy = 0f
    private var bassEnv = 0f
    private var width = 0f
    private var recovery = 1f
    private var peak = 0f
    private val release = exp(-1f / rate)
    private val meter = LoudnessControl(rate, channels)
    var correlation = 0f
    var essCut = 0f
    var separation = 0f
    var gain = 1f

    fun shape(frame: FloatArray, original: FloatArray, analysis: AuroraAnalysis, onset: Float) {
        for (i in detectors.indices) {
            var energy = 0f
            for (ch in frame.indices) {
                val v = detectors[i][ch].process(original[ch])
                energy += v * v
            }
            power[i] += (energy / frame.size - power[i]) * shape
        }
        val strength = t.intensity * 0.01f
        val amount = strength * t.separation * 0.01f
        val voice = power[3] / (power[3] + 0.00002f)
        val rumble = amount * (power[0] / (power[1] + 1e-6f) - 1f).unit() * (1f - onset)
        val congestion = (power[2] / (power[3] + 1e-6f) - 0.45f).unit() * voice
        val bite = (power[4] / (power[3] + 1e-6f) - 0.8f).unit()
        separation = amount * congestion
        val sharp = (power[5] / (power[3] + power[4] + 1e-5f) - 0.6f).unit()
        val target = if (rate < 16000) 0f else strength * t.deEss * 0.01f * max(analysis.sibilance, sharp * 0.55f)
        essCut += (target - essCut) / (rate * if (target > essCut) 0.003f else 0.09f)
        for (ch in frame.indices) {
            var y = frame[ch]
            y += rumble * (low[ch].process(y) - y)
            y += separation * (box[ch].process(y) - y)
            y += separation * (vocal[ch].process(y) - y)
            y += amount * bite * (harsh[ch].process(y) - y)
            y += essCut * (ess[ch].process(y) - y)
            frame[ch] = y
        }
        val mid = (frame[0] + frame.last()) * 0.5f
        if (t.virtualBass > 0) {
            // Rectify only the isolated sub-bass, remove DC and bound the added octave.
            val sub = bassFilter.process(mid)
            bassEnv += (abs(sub) - bassEnv) * shape
            val harmonic = overtone.process(abs(sub)) * (bassEnv / 0.02f).unit()
            val add = harmonic.coerceIn(-0.15f, 0.15f) * t.virtualBass * 0.006f
            for (ch in frame.indices) frame[ch] += add
        }
        if (frame.size != 2) return
        val side = (frame[0] - frame[1]) * 0.5f
        midEnergy += (mid * mid - midEnergy) * shape
        sideEnergy += (side * side - sideEnergy) * shape
        correlation = (midEnergy - sideEnergy) / (midEnergy + sideEnergy + 1e-9f)
        val goal = correlation.unit() * strength * t.width * 0.01f * (1f - analysis.noise)
        width += (goal - width) * if (goal < width) 1f / (rate * 0.005f) else shape
        val delta = width * (0.12f * sideLow.process(side) + 0.49f * sideMid.process(side) +
            0.24f * sideHigh.process(side) * (1f - essCut)) - cross.process(side) * t.crossfeed * 0.003f
        frame[0] += delta
        frame[1] -= delta
    }

    /** Measure post-EQ loudness. Recover only the gain that fits under recent peaks. */
    fun level(original: FloatArray, frame: FloatArray, target: Float, noise: Float) {
        peak *= release
        for (sample in frame) peak = max(peak, abs(sample))
        val desired = meter.update(original, frame, target)
        val headroom = (0.86f / (peak + 1e-6f)).coerceIn(1f, 1.26f)
        // Avoid restoring the level of stationary hiss removed by the preceding filters.
        val suppressRecovery = (noise * t.noise * 0.02f).unit()
        val safe = min(desired, 1f + (headroom - 1f) * (1f - suppressRecovery))
        recovery += (safe - recovery) / (rate * if (safe < recovery) 0.025f else 0.22f)
        gain = recovery
        for (ch in frame.indices) frame[ch] *= gain
    }
}
