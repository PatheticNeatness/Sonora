package com.sonora.music.playback

import com.sonora.music.core.AuroraTuning
import com.sonora.music.core.HeadphoneSignature
import com.sonora.music.core.auroraCenters
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin

// Keep low-frequency, high-Q poles distinct even at 192/384 kHz.
internal class PreciseCoefficients(
    val b0: Double, val b1: Double, val b2: Double, val a1: Double, val a2: Double,
) {
    fun magnitudeDb(w: Double): Double {
        val x = cos(w)
        val y = sin(w)
        fun power(c0: Double, c1: Double, c2: Double): Double {
            val re = c0 + c1 * x + c2 * (2 * x * x - 1)
            val im = c1 * y + c2 * 2 * x * y
            return re * re + im * im
        }
        return 10 * log10((power(b0, b1, b2) / power(1.0, a1, a2).coerceAtLeast(1e-18)).coerceAtLeast(1e-18))
    }
}

internal class AuroraFilter(private val c: PreciseCoefficients) {
    private var z1 = 0.0
    private var z2 = 0.0

    fun process(x: Float): Float {
        val y = c.b0 * x + z1
        z1 = c.b1 * x - c.a1 * y + z2
        z2 = c.b2 * x - c.a2 * y
        return y.toFloat()
    }
}

/** The graph and playback share the exact same EQ design. Excludes content-dependent processing. */
internal class AuroraResponse(tuning: AuroraTuning, private val rate: Int) {
    private val specs = buildList {
        when (tuning.headphones) {
            HeadphoneSignature.NEUTRAL -> Unit
            HeadphoneSignature.BASS_HEAVY -> add(FilterSpec(FilterType.LOW_SHELF, 145.0, -3.5, 0.71))
            HeadphoneSignature.BASS_LIGHT -> add(FilterSpec(FilterType.LOW_SHELF, 110.0, 3.0, 0.71))
            HeadphoneSignature.BRIGHT -> add(FilterSpec(FilterType.HIGH_SHELF, 4800.0, -3.0, 0.71))
            HeadphoneSignature.RECESSED_MIDS -> add(FilterSpec(FilterType.PEAKING, 1550.0, 2.8, 0.75))
        }
        if (tuning.parametric) {
            for (band in tuning.bands) add(
                FilterSpec(FilterType.PEAKING, band.hz.toDouble(), band.db.toDouble(), band.qTenths / 10.0),
            )
        } else {
            for ((i, hz) in auroraCenters.withIndex()) add(
                FilterSpec(FilterType.PEAKING, hz.toDouble(), tuning.graphic[i].toDouble(), 1.414),
            )
        }
    }.filter { it.frequencyHz <= rate * 0.45 && it.gainDb != 0.0 }
    val coefficients = specs.mapNotNull { it.precise(rate) }
    fun db(hz: Double): Double = coefficients.sumOf { it.magnitudeDb(2 * PI * hz / rate) }

    // Sample the response of the cascade as well as exact centers for narrow parametric boosts.
    val preampDb: Double = if (!tuning.autoPreamp || specs.isEmpty()) 0.0 else {
        var peak = 0.0
        for (spec in specs) peak = maxOf(peak, db(spec.frequencyHz))
        for (i in 0..240) peak = maxOf(peak, db(20.0 * (minOf(20000.0, rate * 0.5) / 20.0).pow(i / 240.0)))
        -peak
    }
}

internal class AuroraEqualizer(tuning: AuroraTuning, rate: Int, channels: Int) {
    private val response = AuroraResponse(tuning, rate)
    private val banks = Array(channels) { response.coefficients.map { AuroraFilter(it) }.toTypedArray() }
    private val gain = FloatArray(channels) { ch ->
        val pan = if (channels == 1) 0 else if (ch == 0) tuning.balance else -tuning.balance
        (10.0.pow(response.preampDb / 20) * (1 - maxOf(0, pan) / 100.0)).toFloat()
    }

    fun process(samples: FloatArray) {
        for (ch in samples.indices) {
            var y = samples[ch] * gain[ch]
            for (filter in banks[ch]) y = filter.process(y)
            samples[ch] = y
        }
    }
}
