package com.sonora.music.playback

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Relative loudness estimate, using the two K-weighting stages and a 400 ms
 * moving power estimate. Only the ratio matters, so the LUFS offset cancels.
 * This is a playback gain controller, not an integrated loudness meter.
 */
internal class LoudnessControl(rate: Int, channels: Int) {
    private class Weighting(rate: Int) {
        private val shelf = Biquad(FilterSpec(FilterType.HIGH_SHELF, 1681.97, 4.0, 0.707).toCoefficients(rate)!!)
        private val lowCut = Biquad(FilterSpec(FilterType.HIGHPASS, 38.14, 0.0, 0.5).toCoefficients(rate)!!)
        fun power(x: Float): Float {
            val y = lowCut.process(shelf.process(x))
            return y * y
        }
    }

    private val source = Array(channels) { Weighting(rate) }
    private val processed = Array(channels) { Weighting(rate) }
    private val average = 1f / (rate * 0.4f)
    private val smoothing = 1f / (rate * 0.18f)
    private var dry = 0f
    private var wet = 0f
    private var gain = 1f

    fun update(input: FloatArray, output: FloatArray, target: Float): Float {
        var before = 0f
        var after = 0f
        for (ch in input.indices) {
            before += source[ch].power(input[ch])
            after += processed[ch].power(output[ch])
        }
        dry += average * (before / input.size - dry)
        wet += average * (after / input.size - wet)
        // Don't raise the noise floor in gaps or chase intentional deep EQ cuts.
        val desired = if (dry > 0.00002f && wet > 0.00001f) {
            (target * sqrt(dry / wet)).coerceIn(0.70f, 1.26f)
        } else 1f
        gain += smoothing * (desired - gain)
        return gain
    }
}

/**
 * Stereo-linked peak guard. Estimate intersample peaks at 4x with a windowed
 * sinc, ramp down before peaks and hold through bass cycles. Look-ahead is
 * bounded by the current decoder buffer, keeping timestamps and frame counts
 * unchanged. Recheck the join against emitted PCM before releasing each
 * buffer, including buffers shorter than the interpolation kernel.
 */
internal class LinkedLimiter(rate: Int, private val channels: Int) {
    private val lookAhead = (rate * 4 / 1000).coerceAtLeast(1)
    private val holdTime = rate / 50
    private val release = 1f / (rate * 0.12f)
    private var gain = 1f
    private var hold = 0
    private var limits = FloatArray(0)

    private val history = FloatArray((TAPS - 1) * channels)
    private var historyFrames = 0

    fun apply(audio: FloatArray, frames: Int) {
        if (frames == 0) return
        limitBlock(audio, frames)
        if (historyFrames > 0) guardJoin(audio, frames)
        val count = minOf(history.size, frames * channels)
        history.copyInto(history, startIndex = count)
        audio.copyInto(history, history.size - count, frames * channels - count, frames * channels)
        historyFrames = minOf(TAPS - 1, historyFrames + frames)
    }

    // A previous buffer is already at the sink. Split each FIR window into
    // fixed and adjustable contributions and solve |past + scale * next| <= ceiling.
    // Use one gain for both channels and carry any reduction into the release.
    private fun guardJoin(audio: FloatArray, frames: Int) {
        var scale = 1f
        for (frame in -minOf(historyFrames, TAPS / 2)..minOf(frames - 2, TAPS / 2 - 2)) {
            for (ch in 0 until channels) {
                for (kernel in phases) {
                    var past = 0f
                    var next = 0f
                    for (i in kernel.indices) {
                        val tap = frame + i - (TAPS / 2 - 1)
                        if (tap < 0) {
                            past += kernel[i] * history[history.size + tap * channels + ch]
                        } else if (tap < frames) {
                            next += kernel[i] * audio[tap * channels + ch]
                        }
                    }
                    val peak = past + next * scale
                    if (abs(peak) <= CEILING + 0.0001f) continue
                    // A tiny outer tap cannot repair a peak already in the past.
                    val room = if (next > 0f) CEILING - past else CEILING + past
                    if (room > 0f && next != 0f) scale = minOf(scale, room / abs(next))
                }
            }
        }
        if (scale < 1f) {
            for (i in 0 until frames * channels) audio[i] *= scale
            gain *= scale
            hold = holdTime
        }
    }

    private fun limitBlock(audio: FloatArray, frames: Int) {
        val end = frames * channels
        // A sample bound times the largest absolute tap sum bounds *every*
        // interpolated peak. Avoid all FIR work on safely quiet buffers.
        var maxSample = 0f
        for (i in 0 until end) maxSample = maxOf(maxSample, abs(audio[i]))
        if (maxSample < SAFE_LEVEL) {
            if (gain < 1f) applyEnvelope(audio, frames, limiting = false)
            return
        }
        if (limits.size < frames) limits = FloatArray(frames)
        for (i in 0 until frames) {
            var peak = 0f
            val offset = i * channels
            for (ch in 0 until channels) {
                val pos = offset + ch
                peak = maxOf(peak, abs(audio[pos]))
                if (i == frames - 1) continue
                for (kernel in phases) {
                    var y = 0f
                    var tap = pos - (TAPS / 2 - 1) * channels
                    if (tap >= 0 && tap + (TAPS - 1) * channels < end) {
                        for (weight in kernel) {
                            y += weight * audio[tap]
                            tap += channels
                        }
                    } else {
                        for (weight in kernel) {
                            y += weight * audio[tap.coerceIn(ch, end - channels + ch)]
                            tap += channels
                        }
                    }
                    peak = maxOf(peak, abs(y))
                }
            }
            limits[i] = if (peak > CEILING) CEILING / peak else 1f
        }
        val step = 1f / lookAhead
        for (i in frames - 2 downTo 0) limits[i] = minOf(limits[i], limits[i + 1] + step)
        applyEnvelope(audio, frames, limiting = true)
    }

    private fun applyEnvelope(audio: FloatArray, frames: Int, limiting: Boolean) {
        for (i in 0 until frames) {
            val limit = if (limiting) limits[i] else 1f
            if (limit <= gain) {
                gain = limit
                hold = holdTime
            } else if (limit < 1f && limit < gain * 1.002f) {
                // A slightly lower crest on the next bass cycle is still a
                // sustained peak. Releasing between cycles modulates the tone.
                hold = holdTime
            } else if (hold > 0) {
                hold--
            } else {
                gain = minOf(limit, gain + (1f - gain) * release)
                if (gain > 0.9999f && limit == 1f) gain = 1f
            }
            for (ch in 0 until channels) audio[i * channels + ch] *= gain
        }
    }

    private companion object {
        const val CEILING = 0.885f // just below -1 dBFS, including a small interpolation margin
        const val TAPS = 12
        val phases = Array(3) { phase ->
            val kernel = FloatArray(TAPS) { i ->
                val x = i - (TAPS / 2 - 1) - (phase + 1) * 0.25
                (sin(PI * x) / (PI * x) * (0.5 + 0.5 * cos(2 * PI * x / TAPS))).toFloat()
            }
            val sum = kernel.sum()
            for (i in kernel.indices) kernel[i] /= sum
            kernel
        }
        val SAFE_LEVEL = CEILING / phases.maxOf { taps -> taps.fold(0f) { sum, tap -> sum + abs(tap) } }
    }
}
