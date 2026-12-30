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
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** One input frame per output frame. The decoder's PCM precision is retained through the effects. */
internal class SoundEnhancementProcessor(
    initialSettings: SoundEnhancementSettings = SoundEnhancementSettings(),
) : BaseAudioProcessor() {
    @Volatile
    private var requestedSettings = initialSettings.forPlayback()
    @Volatile
    var mediaVolume = 1f
    @Volatile var auroraReading: AuroraReading? = null
        private set
    private var lookAhead: AuroraLimiter? = null
    val bufferedFrames: Int get() = lookAhead?.pending ?: 0
    private var passedDry = false
    private var current: Profile? = null
    private var fading: Profile? = null
    private var remaining = 0
    private var source = FloatArray(0)

    fun updateSettings(settings: SoundEnhancementSettings) {
        requestedSettings = settings.forPlayback()
    }

    fun bypassIfDisabled(): Boolean {
        if (requestedSettings.hasActiveProcessing || current?.settings?.hasActiveProcessing == true || remaining > 0) return false
        passedDry = true
        return true
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat) = inputAudioFormat

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        passedDry = false
        lookAhead = null
        auroraReading = null
        current = null
        fading = null
        remaining = 0
    }

    override fun onReset() {
        onFlush(AudioProcessor.StreamMetadata.DEFAULT)
        source = FloatArray(0)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        val input = inputBuffer.slice().order(ByteOrder.LITTLE_ENDIAN)
        val format = inputAudioFormat
        val output = replaceOutputBuffer(input.remaining() + bufferedFrames * format.bytesPerFrame)
            .order(ByteOrder.LITTLE_ENDIAN)
        val target = requestedSettings
        val channels = format.channelCount
        val rate = format.sampleRate
        if (!supports(format) || (!target.hasActiveProcessing && bypassIfDisabled())) {
            output.put(input).flip()
            inputBuffer.position(inputBuffer.limit())
            return
        }
        val duration = rate * 30 / 1000
        if (current?.settings != target && remaining == 0) {
            fading = current ?: if (passedDry) Profile(SoundEnhancementSettings(), rate, channels, 1f) else null
            current = Profile(target, rate, channels, current?.comparisonGain ?: 1f)
            if (fading != null) remaining = duration
        }
        val active = checkNotNull(current)
        val frames = input.remaining() / format.bytesPerFrame
        val count = frames * channels
        if (source.size < count) source = FloatArray(count)
        for (i in 0 until count) source[i] = input.readSample(format.encoding)
        val previous = fading
        val transition = minOf(frames, remaining)
        if (active.settings.aurora.enabled && lookAhead == null) lookAhead = AuroraLimiter(rate, channels)
        val volume = mediaVolume
        previous?.render(source, transition, volume)
        val processedFrames = if (active.settings.hasActiveProcessing) frames else transition
        active.render(source, processedFrames, volume)
        for (i in 0 until processedFrames) {
            val weight = remaining.toFloat() / duration
            for (ch in 0 until channels) {
                val j = i * channels + ch
                val y = active.result[j]
                val mixed = if (previous != null && remaining > 0) y + weight * (previous.result[j] - y) else y
                active.result[j] = mixed
            }
            val limiter = lookAhead
            if (limiter == null) {
                for (ch in 0 until channels) output.writeSample(active.result[i * channels + ch], format.encoding)
            } else if (limiter.push(active.result, i * channels)) {
                for (sample in limiter.output) output.writeSample(sample, format.encoding)
            }
            if (remaining > 0 && --remaining == 0) {
                fading = null
                if (!active.settings.aurora.enabled) drainLookAhead(output)
            }
        }
        auroraReading = active.reading(lookAhead?.appliedGain ?: 1f)
        // Copy the dry tail byte for byte, including 32-bit LSBs and incomplete frames.
        input.position(processedFrames * format.bytesPerFrame)
        output.put(input).flip()
        inputBuffer.position(inputBuffer.limit())
    }

    private fun drainLookAhead(output: ByteBuffer) {
        lookAhead?.drain { frame ->
            for (sample in frame) output.writeSample(sample, inputAudioFormat.encoding)
        }
        lookAhead = null
    }

    override fun onQueueEndOfStream() {
        if (bufferedFrames == 0) return
        val out = replaceOutputBuffer(bufferedFrames * inputAudioFormat.bytesPerFrame).order(ByteOrder.LITTLE_ENDIAN)
        drainLookAhead(out)
        out.flip()
    }

    private fun ByteBuffer.readSample(encoding: Int): Float = when (encoding) {
        C.ENCODING_PCM_16BIT -> short / 32768f
        C.ENCODING_PCM_24BIT -> ((get().toInt() and 255) or (short.toInt() shl 8)) / 8388608f
        C.ENCODING_PCM_32BIT -> int / 2147483648f
        else -> float.let { if (it.isFinite()) it.coerceIn(-4f, 4f) else 0f }
    }

    private fun ByteBuffer.writeSample(value: Float, encoding: Int) {
        val safe = if (value.isFinite()) value else 0f
        when (encoding) {
            C.ENCODING_PCM_16BIT -> putShort((safe * 32768f).roundToInt().coerceIn(-32768, 32767).toShort())
            C.ENCODING_PCM_24BIT -> {
                val sample = (safe * 8388608f).roundToInt().coerceIn(-8388608, 8388607)
                put(sample.toByte())
                putShort((sample shr 8).toShort())
            }
            C.ENCODING_PCM_32BIT -> putInt((safe * 2147483648f).roundToInt())
            else -> putFloat(safe)
        }
    }

    private class Profile(
        val settings: SoundEnhancementSettings,
        rate: Int,
        private val channels: Int,
        previousGain: Float,
    ) {
        private val aurora = if (settings.aurora.enabled && !settings.compareDry) {
            AuroraEngine(settings.aurora.tuning, rate, channels)
        } else null
        private val sound = settings.adaptive.normalized()
        fun reading(gain: Float) = aurora?.reading(gain)
        private val adaptive = if (sound.active) AdaptiveEnhancer(sound, rate, channels) else null
        private val loudness = if (sound.active) LoudnessControl(rate, channels) else null
        private val target = if (sound.preserveVolume) 1f else 1f + 0.1885f * sound.intensity / 100f
        private val eq = if (settings.eqActive) Equalizer(settings, rate, channels) else null
        private val limiter = if (settings.aurora.enabled) null else LinkedLimiter(rate, channels)
        private val frame = FloatArray(channels)
        private val original = FloatArray(channels)
        private var dryEnergy = 0f
        private var wetEnergy = 0f
        private val average = 1f / (rate * 0.4f)
        var comparisonGain = previousGain
            private set
        var result = FloatArray(0)
            private set

        fun render(source: FloatArray, frames: Int, volume: Float) {
            val count = frames * channels
            if (result.size < count) result = FloatArray(count)
            if (!settings.hasActiveProcessing) {
                source.copyInto(result, endIndex = count)
                return
            }
            // Hold the most recent measured ratio during the momentary comparison.
            // Re-learning it while the filters warm up would modulate the original.
            if (settings.compareDry) {
                for (i in 0 until count) result[i] = source[i] * comparisonGain
                limiter?.apply(result, frames)
                return
            }
            for (i in 0 until frames) {
                val offset = i * channels
                for (ch in frame.indices) {
                    original[ch] = source[offset + ch]
                    frame[ch] = original[ch]
                }
                // Even during a tab switch each profile receives the original PCM independently.
                val gain = if (aurora != null) {
                    aurora.process(frame, original, volume)
                    1f
                } else {
                    adaptive?.process(frame)
                    eq?.process(frame)
                    loudness?.update(original, frame, target) ?: 1f
                }
                for (ch in frame.indices) result[offset + ch] = frame[ch] * gain
            }
            limiter?.apply(result, frames)
            // Estimate the level for original comparison. Aurora limits both paths after mixing.
            for (i in 0 until frames) {
                var dry = 0f
                var wet = 0f
                for (ch in frame.indices) {
                    val j = i * channels + ch
                    dry += source[j] * source[j]
                    wet += result[j] * result[j]
                }
                dryEnergy += average * (dry - dryEnergy)
                wetEnergy += average * (wet - wetEnergy)
                if (dryEnergy > 1e-7f) {
                    comparisonGain += average * (sqrt(wetEnergy / dryEnergy).coerceIn(0.25f, 1.8f) - comparisonGain)
                }
            }
        }
    }

    private class Equalizer(settings: SoundEnhancementSettings, rate: Int, channels: Int) {
        private val strength = settings.strengthPercent.coerceIn(0, 100) / 100f
        private val coefficients = toneSpecs(settings).mapNotNull { it?.toCoefficients(rate) }
        private val banks = Array(channels) { coefficients.map { c -> Biquad(c) }.toTypedArray() }
        private val clean = settings.preset == SoundEnhancementPreset.OLD_RECORDINGS && settings.hissReduction
        private val low = FloatArray(channels)
        private val smoothing = (1 - exp(-2 * PI * 4500 / rate)).toFloat()
        private val decay = exp(-1.0 / (0.080 * rate)).toFloat()
        private val attack = (1 - exp(-1.0 / (0.002 * rate))).toFloat()
        private var envelope = 0f
        private var attenuation = 0f

        fun process(frame: FloatArray) {
            if (clean) {
                envelope *= decay
                for (ch in frame.indices) {
                    low[ch] += smoothing * (frame[ch] - low[ch])
                    envelope = maxOf(envelope, abs(frame[ch] - low[ch]))
                }
                val reduction = 0.85f * (1f - envelope / 0.012f).coerceIn(0f, 1f)
                attenuation += (reduction - attenuation) * if (reduction < attenuation) attack else 1f - decay
            }
            for (ch in frame.indices) {
                val x = frame[ch]
                var y = x - attenuation * (x - low[ch])
                for (filter in banks[ch]) y = filter.process(y)
                frame[ch] = x + strength * (y - x)
            }
        }
    }

    companion object {
        fun supports(format: AudioProcessor.AudioFormat): Boolean =
            format.channelCount in 1..2 && format.sampleRate in 8000..384000 && when (format.encoding) {
                C.ENCODING_PCM_16BIT, C.ENCODING_PCM_24BIT, C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> true
                else -> false
            }
    }
}
