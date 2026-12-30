package com.sonora.music.playback

import com.sonora.music.core.SoundEnhancementPreset
import com.sonora.music.core.SoundEnhancementSettings
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

internal data class FilterSpec(
    val type: FilterType,
    val frequencyHz: Double,
    val gainDb: Double,
    val q: Double,
) {
    fun toCoefficients(sampleRate: Int): Coefficients? = precise(sampleRate)?.run {
        Coefficients(b0.toFloat(), b1.toFloat(), b2.toFloat(), a1.toFloat(), a2.toFloat())
    }

    fun precise(sampleRate: Int): PreciseCoefficients? {
        if (sampleRate <= 0) return null
        if (type != FilterType.HIGHPASS && type != FilterType.BANDPASS && abs(gainDb) < 0.01) return null
        val clampedFrequency = frequencyHz.coerceIn(20.0, sampleRate * 0.45)
        val w0 = 2.0 * PI * clampedFrequency / sampleRate
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = sinW0 / (2.0 * q.coerceAtLeast(0.1))
        val a = 10.0.pow(gainDb / 40.0)
        val b0: Double
        val b1: Double
        val b2: Double
        val a0: Double
        val a1: Double
        val a2: Double
        when (type) {
            FilterType.LOW_SHELF -> {
                val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
                b0 = a * ((a + 1) - (a - 1) * cosW0 + twoSqrtAAlpha)
                b1 = 2 * a * ((a - 1) - (a + 1) * cosW0)
                b2 = a * ((a + 1) - (a - 1) * cosW0 - twoSqrtAAlpha)
                a0 = (a + 1) + (a - 1) * cosW0 + twoSqrtAAlpha
                a1 = -2 * ((a - 1) + (a + 1) * cosW0)
                a2 = (a + 1) + (a - 1) * cosW0 - twoSqrtAAlpha
            }
            FilterType.HIGH_SHELF -> {
                val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
                b0 = a * ((a + 1) + (a - 1) * cosW0 + twoSqrtAAlpha)
                b1 = -2 * a * ((a - 1) + (a + 1) * cosW0)
                b2 = a * ((a + 1) + (a - 1) * cosW0 - twoSqrtAAlpha)
                a0 = (a + 1) - (a - 1) * cosW0 + twoSqrtAAlpha
                a1 = 2 * ((a - 1) - (a + 1) * cosW0)
                a2 = (a + 1) - (a - 1) * cosW0 - twoSqrtAAlpha
            }
            FilterType.PEAKING -> {
                b0 = 1 + alpha * a
                b1 = -2 * cosW0
                b2 = 1 - alpha * a
                a0 = 1 + alpha / a
                a1 = -2 * cosW0
                a2 = 1 - alpha / a
            }
            FilterType.HIGHPASS -> {
                b0 = (1 + cosW0) / 2
                b1 = -(1 + cosW0)
                b2 = (1 + cosW0) / 2
                a0 = 1 + alpha
                a1 = -2 * cosW0
                a2 = 1 - alpha
            }
            FilterType.BANDPASS -> {
                b0 = alpha
                b1 = 0.0
                b2 = -alpha
                a0 = 1 + alpha
                a1 = -2 * cosW0
                a2 = 1 - alpha
            }
        }
        return PreciseCoefficients(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
    }
}

internal enum class FilterType { HIGHPASS, BANDPASS, LOW_SHELF, PEAKING, HIGH_SHELF }

internal data class Coefficients(
    val b0: Float,
    val b1: Float,
    val b2: Float,
    val a1: Float,
    val a2: Float,
)

internal class Biquad(private val c: Coefficients) {
    private var z1 = 0f
    private var z2 = 0f

    fun process(x: Float): Float {
        val y = c.b0 * x + z1
        z1 = c.b1 * x - c.a1 * y + z2
        z2 = c.b2 * x - c.a2 * y
        return y
    }
}

internal fun toneSpecs(settings: SoundEnhancementSettings): List<FilterSpec?> {
    val bassExtra = settings.bassBoostPercent.coerceIn(-100, 100) / 100.0 * 4.5
    val clarityExtra = settings.clarityPercent.coerceIn(-100, 100) / 100.0 * 4.5
    var highPass: FilterSpec? = null
    var lowShelfFreq = 105.0
    var lowShelfGain = bassExtra
    var body: FilterSpec? = null
    var presenceFreq = 3200.0
    var presenceGain = 2.8 + clarityExtra
    var presenceQ = 0.9
    var airGain = 1.2
    var airFreq = 8000.0
    when (settings.preset) {
        SoundEnhancementPreset.CLARITY -> {
            lowShelfFreq = 110.0
            body = FilterSpec(FilterType.PEAKING, 2400.0, 1.2, 0.8)
            presenceGain = 2.8 + clarityExtra
        }
        SoundEnhancementPreset.VOCALS -> {
            lowShelfFreq = 120.0
            lowShelfGain = -0.8 + bassExtra
            body = FilterSpec(FilterType.PEAKING, 1750.0, 3.8, 0.85)
            presenceFreq = 3200.0
            presenceGain = 1.2 + clarityExtra
            airGain = 1.0
            airFreq = 7000.0
        }
        SoundEnhancementPreset.BASS_BOOST -> {
            lowShelfFreq = 90.0
            lowShelfGain = 4.8 + bassExtra
            body = null
            presenceGain = clarityExtra
            airGain = 0.6
            airFreq = 7500.0
        }
        SoundEnhancementPreset.OLD_RECORDINGS -> {
            if (settings.rumbleCut) highPass = FilterSpec(FilterType.HIGHPASS, 75.0, 0.0, 0.707)
            lowShelfFreq = 110.0
            lowShelfGain = bassExtra
            body = FilterSpec(FilterType.PEAKING, 350.0, -1.6, 1.0)
            presenceFreq = 3000.0
            presenceGain = 3.2 + clarityExtra
            presenceQ = 0.85
            airGain = if (settings.airLift) 1.6 else 0.0
            airFreq = 7500.0
        }
    }
    return listOf(
        highPass,
        if (abs(lowShelfGain) >= 0.01) {
            FilterSpec(FilterType.LOW_SHELF, lowShelfFreq, lowShelfGain, 0.707)
        } else {
            null
        },
        body,
        if (abs(presenceGain) >= 0.01) {
            FilterSpec(FilterType.PEAKING, presenceFreq, presenceGain, presenceQ)
        } else {
            null
        },
        if (abs(airGain) >= 0.01) {
            FilterSpec(FilterType.HIGH_SHELF, airFreq, airGain, 0.707)
        } else {
            null
        },
    )
}
