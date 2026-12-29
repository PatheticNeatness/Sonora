package com.sonora.music.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import com.sonora.music.core.SoundEnhancementPreset
import com.sonora.music.core.SoundEnhancementSettings
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Real-time PCM16 tone shaping and adaptive restoration for playback:
 * - adaptive high-frequency harmonic restoration & frequency-selective stereo widening
 *   (DSEE / Sound Enhancer style — strongest on older/rolled-off tracks, subtle on modern tracks)
 * - curated EQ presets (clarity, vocals, bass, cleanup for old recordings) + bass/clarity shelves
 * - automatic headroom, a stereo-linked peak limiter and 30 ms profile crossfades
 *
 * Disabled settings are a bit-exact pass-through. The processor only handles PCM16 mono/stereo
 * and passes other formats through.
 */
internal class SoundEnhancementProcessor(
    initialSettings: SoundEnhancementSettings = SoundEnhancementSettings(),
) : BaseAudioProcessor() {

    @Volatile
    private var requestedSettings: SoundEnhancementSettings = initialSettings

    private var current: Profile? = null
    private var fading: Profile? = null
    private var remaining = 0
    private val frame = FloatArray(2)

    fun updateSettings(settings: SoundEnhancementSettings) {
        requestedSettings = settings
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat) = inputAudioFormat

    override fun onFlush() {
        current = null
        fading = null
        remaining = 0
    }

    override fun onReset() = onFlush()

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        val input = inputBuffer.slice().order(ByteOrder.LITTLE_ENDIAN)
        val output = replaceOutputBuffer(input.remaining()).order(ByteOrder.LITTLE_ENDIAN)
        val target = requestedSettings
        val channels = inputAudioFormat.channelCount
        val rate = inputAudioFormat.sampleRate
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || channels !in 1..2 || rate < 1000) {
            output.put(input).flip()
            inputBuffer.position(inputBuffer.limit())
            return
        }
        // Finish a running fade before accepting the latest slider value. At most two banks run.
        val duration = rate * 30 / 1000
        if (current?.settings != target && remaining == 0) {
            fading = current
            current = Profile(target, rate, channels, current?.comparisonGain)
            if (fading != null) remaining = duration
        }
        val active = checkNotNull(current)
        while (input.remaining() >= channels * 2) {
            if (active.bypass && remaining == 0) break
            for (ch in 0 until channels) frame[ch] = input.short / 32768f
            active.process(frame)
            val old = fading
            old?.process(frame)
            val weight = remaining.toFloat() / duration
            for (ch in 0 until channels) {
                val value = active.result[ch]
                val mixed = if (old == null) value else value + weight * (old.result[ch] - value)
                output.putShort((mixed * 32768f).roundToInt().coerceIn(-32768, 32767).toShort())
            }
            if (remaining > 0 && --remaining == 0) fading = null
        }
        output.put(input).flip()
        inputBuffer.position(inputBuffer.limit())
    }

    private class Profile(
        val settings: SoundEnhancementSettings,
        rate: Int,
        private val channels: Int,
        previousGain: Float?,
    ) {
        private val eqActive = settings.enabled && settings.strengthPercent > 0
        private val restoreActive = settings.detailRestoration
        val bypass = !eqActive && !restoreActive
        private val strength = settings.strengthPercent.coerceIn(0, 100) / 100f

        private val eqCoefficients = if (!eqActive) emptyList() else
            toneSpecs(settings).mapNotNull { it?.toCoefficients(rate) }
        private val eqBanks = Array(channels) { eqCoefficients.map { c -> Biquad(c) }.toTypedArray() }
        private val eqGain = if (!eqActive) 1f else headroom(eqCoefficients, rate)

        // Adaptive restoration (DSEE / Sound Enhancer style): subtle broadband mastering curve +
        // noise-gated harmonic exciter (>7.2 kHz) + frequency-selective M/S widening (>240 Hz).
        private val restoreCoefficients = if (!restoreActive) emptyList() else
            restorationSpecs().mapNotNull { it.toCoefficients(rate) }
        private val restoreBanks = Array(channels) { restoreCoefficients.map { c -> Biquad(c) }.toTypedArray() }
        private val restoreGain = if (!restoreActive) 1f else headroom(restoreCoefficients, rate) * 0.93f
        private val carrierBanks = if (!restoreActive) emptyArray() else
            FilterSpec(FilterType.BANDPASS, 4000.0, 0.0, 0.85).toCoefficients(rate)?.let { c ->
                Array(channels) { Biquad(c) }
            } ?: emptyArray()
        private val airSenseBanks = if (!restoreActive) emptyArray() else
            FilterSpec(FilterType.HIGHPASS, 9000.0, 0.0, 0.707).toCoefficients(rate)?.let { c ->
                Array(channels) { Biquad(c) }
            } ?: emptyArray()
        private val harmonicHpBanks = if (!restoreActive) emptyArray() else
            FilterSpec(FilterType.HIGHPASS, 7200.0, 0.0, 0.707).toCoefficients(rate)?.let { c ->
                Array(channels) { Biquad(c) }
            } ?: emptyArray()
        private val adaptAlpha = 1f / (rate * 0.25f)
        private val sideLowAlpha = (1.0 - kotlin.math.exp(-2.0 * PI * 240.0 / rate)).toFloat()
        private var carrierEnergy = 0f
        private var airEnergy = 0f
        private var sideLow = 0f

        private val clean = eqActive && settings.preset == SoundEnhancementPreset.OLD_RECORDINGS && settings.hissReduction
        private val low = FloatArray(channels)
        private val smoothing = (1 - kotlin.math.exp(-2 * PI * 4500 / rate)).toFloat()
        private val decay = kotlin.math.exp(-1.0 / (0.080 * rate)).toFloat()
        private val attack = (1 - kotlin.math.exp(-1.0 / (0.002 * rate))).toFloat()
        private var envelope = 0f
        private var attenuation = 0f
        private var limiterGain = 1f
        private var dryEnergy = 0f
        private var wetEnergy = 0f
        private val average = 1f / (rate * 0.4f)
        private val initialGain = eqGain * restoreGain
        var comparisonGain = if (settings.compareDry) previousGain ?: initialGain else initialGain
            private set
        val result = FloatArray(channels)
        private val stageBuffer = FloatArray(channels)

        fun process(input: FloatArray) {
            if (bypass) {
                for (ch in 0 until channels) result[ch] = input[ch]
                return
            }
            for (ch in 0 until channels) stageBuffer[ch] = input[ch]

            if (restoreActive) {
                var midSq = 0f
                var airSq = 0f
                if (carrierBanks.size == channels && airSenseBanks.size == channels && harmonicHpBanks.size == channels) {
                    for (ch in 0 until channels) {
                        val x = stageBuffer[ch]
                        val carrier = carrierBanks[ch].process(x)
                        val air = airSenseBanks[ch].process(x)
                        midSq += carrier * carrier
                        airSq += air * air
                        result[ch] = carrier
                    }
                    carrierEnergy += adaptAlpha * (midSq / channels - carrierEnergy)
                    airEnergy += adaptAlpha * (airSq / channels - airEnergy)
                    val carrierRms = sqrt(carrierEnergy)
                    val airRms = sqrt(airEnergy)
                    val brightnessRatio = airRms / (carrierRms + 1e-5f)
                    // Older / rolled-off tracks have less air relative to upper-mids and receive stronger restoration.
                    val dullness = (1f - (brightnessRatio / 0.55f) * 0.62f).coerceIn(0.38f, 1.0f)
                    val gate = ((carrierRms - 0.004f) / 0.016f).coerceIn(0f, 1f)
                    val exciterMix = 0.34f * dullness * gate
                    for (ch in 0 until channels) {
                        val c = result[ch]
                        val even = (c * c) / (abs(c) + 0.08f)
                        val odd = c - tanh((c * 2.2f).toDouble()).toFloat() / 2.2f
                        val harmonic = harmonicHpBanks[ch].process(0.55f * even + 0.35f * odd)
                        var shaped = stageBuffer[ch]
                        for (stage in restoreBanks[ch]) shaped = stage.process(shaped)
                        stageBuffer[ch] = (shaped + harmonic * exciterMix) * restoreGain
                    }
                } else {
                    for (ch in 0 until channels) {
                        var shaped = stageBuffer[ch]
                        for (stage in restoreBanks[ch]) shaped = stage.process(shaped)
                        stageBuffer[ch] = shaped * restoreGain
                    }
                }
                // Gentle Apple Music Sound Enhancer–style stereo stage opening above 240 Hz (bass stays centered).
                if (channels == 2) {
                    val mid = 0.5f * (stageBuffer[0] + stageBuffer[1])
                    val side = 0.5f * (stageBuffer[0] - stageBuffer[1])
                    sideLow += sideLowAlpha * (side - sideLow)
                    val sideHigh = side - sideLow
                    val widenedSide = side + 0.18f * sideHigh
                    stageBuffer[0] = mid + widenedSide
                    stageBuffer[1] = mid - widenedSide
                }
            }

            // Linked high-band downward expansion reduces steady low-level hiss between notes.
            if (clean) {
                envelope *= decay
                for (ch in 0 until channels) {
                    val s = stageBuffer[ch]
                    low[ch] += smoothing * (s - low[ch])
                    envelope = maxOf(envelope, abs(s - low[ch]))
                }
                val reduction = 0.85f * (1f - envelope / 0.012f).coerceIn(0f, 1f)
                attenuation += (reduction - attenuation) * if (reduction < attenuation) attack else 1f - decay
            }
            var peak = 0f
            var dry = 0f
            var wet = 0f
            for (ch in 0 until channels) {
                val raw = input[ch]
                val base = stageBuffer[ch]
                val mixed = if (eqActive) {
                    var y = if (clean) base - attenuation * (base - low[ch]) else base
                    for (stage in eqBanks[ch]) y = stage.process(y)
                    base + strength * (y * eqGain - base)
                } else {
                    base
                }
                result[ch] = mixed
                peak = maxOf(peak, abs(mixed))
                dry += raw * raw
                wet += mixed * mixed
            }
            // Track short-term RMS for level-matched A/B. Dry comparison never boosts above unity.
            dryEnergy += average * (dry - dryEnergy)
            wetEnergy += average * (wet - wetEnergy)
            if (dryEnergy > 1e-7f) {
                comparisonGain += average * (sqrt(wetEnergy / dryEnergy).coerceIn(0f, 1f) - comparisonGain)
            }
            val ceiling = if (peak > 0.99f) 0.99f / peak else 1f
            limiterGain = minOf(ceiling, 1f - (1f - limiterGain) * decay)
            for (ch in 0 until channels) {
                result[ch] = if (settings.compareDry) input[ch] * comparisonGain else result[ch] * limiterGain
            }
        }
    }

    private data class FilterSpec(
        val type: FilterType,
        val frequencyHz: Double,
        val gainDb: Double,
        val q: Double,
    ) {
        fun toCoefficients(sampleRate: Int): Coefficients? {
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
            return Coefficients(
                b0 = (b0 / a0).toFloat(),
                b1 = (b1 / a0).toFloat(),
                b2 = (b2 / a0).toFloat(),
                a1 = (a1 / a0).toFloat(),
                a2 = (a2 / a0).toFloat(),
            )
        }
    }

    private enum class FilterType { HIGHPASS, BANDPASS, LOW_SHELF, PEAKING, HIGH_SHELF }

    private data class Coefficients(
        val b0: Float,
        val b1: Float,
        val b2: Float,
        val a1: Float,
        val a2: Float,
    )

    private class Biquad(private val c: Coefficients) {
        private var z1 = 0f
        private var z2 = 0f

        fun process(x: Float): Float {
            val y = c.b0 * x + z1
            z1 = c.b1 * x - c.a1 * y + z2
            z2 = c.b2 * x - c.a2 * y
            return y
        }
    }

    private companion object {
        // Sample the combined response, including overlapping peaks. Reserve another 1 dB.
        fun headroom(filters: List<Coefficients>, rate: Int): Float {
            var peakPower = 1.0
            for (i in 0..192) {
                val omega = if (i == 0) 0.0 else PI * (20.0 / rate).pow(1.0 - i / 192.0)
                val c = cos(omega)
                val s = sin(omega)
                fun power(a: Double, b: Float, d: Float): Double {
                    val real = a + b * c + d * (2 * c * c - 1)
                    val imaginary = s * (b + 2 * d * c)
                    return real * real + imaginary * imaginary
                }
                var response = 1.0
                for (f in filters) {
                    response *= power(f.b0.toDouble(), f.b1, f.b2) / power(1.0, f.a1, f.a2)
                }
                peakPower = maxOf(peakPower, response)
            }
            return (0.89125 / sqrt(peakPower)).toFloat()
        }

        fun restorationSpecs(): List<FilterSpec> = listOf(
            FilterSpec(FilterType.HIGHPASS, 30.0, 0.0, 0.707),
            FilterSpec(FilterType.LOW_SHELF, 85.0, 0.8, 0.707),
            FilterSpec(FilterType.PEAKING, 300.0, -0.7, 1.1),
            FilterSpec(FilterType.PEAKING, 3400.0, 1.1, 0.9),
            FilterSpec(FilterType.HIGH_SHELF, 10500.0, 1.2, 0.707),
        )

        fun toneSpecs(settings: SoundEnhancementSettings): List<FilterSpec?> {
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
    }
}
