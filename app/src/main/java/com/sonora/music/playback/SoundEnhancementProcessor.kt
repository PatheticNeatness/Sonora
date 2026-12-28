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
 * Real-time PCM16 tone shaping for playback:
 * - curated presets (clarity, vocals, bass, cleanup for old recordings)
 * - optional extra bass / clarity shelves on top of the preset
 * - a transparent soft limiter so boosted bands never hard-clip
 *
 * Disabled settings are a bit-exact pass-through. The processor only handles PCM16 mono/stereo
 * (what ExoPlayer's decoder outputs with float output disabled); anything else is passed through.
 */
internal class SoundEnhancementProcessor(
    initialSettings: SoundEnhancementSettings = SoundEnhancementSettings(),
) : BaseAudioProcessor() {

    @Volatile
    private var requestedSettings: SoundEnhancementSettings = initialSettings

    private var sampleRate: Int = 0
    private var channelCount: Int = 0
    private var pcmSupported: Boolean = false
    private var appliedSettings: SoundEnhancementSettings? = null
    private var stages: Array<Array<Biquad>> = emptyArray()

    fun updateSettings(settings: SoundEnhancementSettings) {
        requestedSettings = settings
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        sampleRate = inputAudioFormat.sampleRate
        channelCount = inputAudioFormat.channelCount
        pcmSupported = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT && channelCount in 1..2
        resetFilters()
        appliedSettings = null
        return inputAudioFormat
    }

    override fun onFlush() {
        resetFilters()
        appliedSettings = null
    }

    override fun onReset() {
        resetFilters()
        appliedSettings = null
        sampleRate = 0
        channelCount = 0
        pcmSupported = false
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        val byteCount = inputBuffer.remaining()
        val input = inputBuffer.order(ByteOrder.LITTLE_ENDIAN)
        val output = replaceOutputBuffer(byteCount).order(ByteOrder.LITTLE_ENDIAN)

        val target = requestedSettings
        if (!pcmSupported || !target.enabled) {
            if (appliedSettings != null) {
                resetFilters()
                appliedSettings = null
            }
            output.put(input)
            output.flip()
            return
        }

        if (target != appliedSettings || stages.isEmpty()) {
            applyProfile(target)
            appliedSettings = target
        }

        val frameSize = channelCount * 2
        val frames = byteCount / frameSize
        for (i in 0 until frames) {
            for (channel in 0 until channelCount) {
                var sample = input.short.toFloat() / 32768f
                val channelStages = stages[channel]
                for (stageIndex in channelStages.indices) {
                    sample = channelStages[stageIndex].process(sample)
                }
                sample = softLimit(sample)
                val pcm = (sample.coerceIn(-1f, 1f) * 32767f).roundToInt().coerceIn(-32768, 32767)
                output.putShort(pcm.toShort())
            }
        }
        // Preserve any trailing incomplete frame unchanged rather than dropping it.
        val tail = byteCount - frames * frameSize
        if (tail > 0) {
            val remaining = ByteArray(tail)
            input.get(remaining)
            output.put(remaining)
        }
        input.position(input.limit())
        output.flip()
    }

    private fun resetFilters() {
        for (channel in stages) {
            for (filter in channel) filter.reset(active = false)
        }
    }

    private fun applyProfile(settings: SoundEnhancementSettings) {
        if (stages.size != channelCount) {
            stages = Array(channelCount) { Array(STAGE_COUNT) { Biquad() } }
        }
        val specs = toneSpecs(settings, sampleRate)
        val coefficients = specs.map { spec -> spec?.toCoefficients(sampleRate) }
        for (channel in 0 until channelCount) {
            for (stageIndex in 0 until STAGE_COUNT) {
                val coeffs = coefficients[stageIndex]
                if (coeffs == null) {
                    stages[channel][stageIndex].reset(active = false)
                } else {
                    stages[channel][stageIndex].configure(coeffs)
                }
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
            if (type != FilterType.HIGHPASS && abs(gainDb) < 0.01) return null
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

    private enum class FilterType { HIGHPASS, LOW_SHELF, PEAKING, HIGH_SHELF }

    private data class Coefficients(
        val b0: Float,
        val b1: Float,
        val b2: Float,
        val a1: Float,
        val a2: Float,
    )

    private class Biquad {
        private var active = false
        private var b0 = 1f
        private var b1 = 0f
        private var b2 = 0f
        private var a1 = 0f
        private var a2 = 0f
        private var z1 = 0f
        private var z2 = 0f

        fun configure(c: Coefficients) {
            if (!active) {
                z1 = 0f
                z2 = 0f
                active = true
            }
            b0 = c.b0
            b1 = c.b1
            b2 = c.b2
            a1 = c.a1
            a2 = c.a2
        }

        fun reset(active: Boolean) {
            this.active = active
            z1 = 0f
            z2 = 0f
            if (!active) {
                b0 = 1f
                b1 = 0f
                b2 = 0f
                a1 = 0f
                a2 = 0f
            }
        }

        fun process(x: Float): Float {
            if (!active) return x
            val y = b0 * x + z1
            z1 = b1 * x - a1 * y + z2
            z2 = b2 * x - a2 * y
            return y
        }
    }

    private companion object {
        const val STAGE_COUNT = 5
        const val THRESHOLD = 0.88f

        fun softLimit(x: Float): Float {
            val magnitude = abs(x)
            if (magnitude <= THRESHOLD) return x
            val compressed = THRESHOLD + (1f - THRESHOLD) *
                tanh(((magnitude - THRESHOLD) / (1f - THRESHOLD)).toDouble()).toFloat()
            return if (x < 0f) -compressed else compressed
        }

        /**
         * Five ordered stages: rumble high-pass, low shelf, body peak, presence peak, air shelf.
         * Sliders add a conservative amount on top of the chosen preset.
         */
        fun toneSpecs(settings: SoundEnhancementSettings, sampleRate: Int): List<FilterSpec?> {
            val bassExtra = settings.bassBoostPercent.coerceIn(0, 100) / 100.0 * 4.5
            val clarityExtra = settings.clarityPercent.coerceIn(0, 100) / 100.0 * 4.5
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
                    highPass = FilterSpec(FilterType.HIGHPASS, 75.0, 0.0, 0.707)
                    lowShelfFreq = 110.0
                    lowShelfGain = bassExtra
                    body = FilterSpec(FilterType.PEAKING, 350.0, -1.6, 1.0)
                    presenceFreq = 3000.0
                    presenceGain = 3.2 + clarityExtra
                    presenceQ = 0.85
                    airGain = 1.6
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
