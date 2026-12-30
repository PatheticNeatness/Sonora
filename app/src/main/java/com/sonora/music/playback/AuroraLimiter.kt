package com.sonora.music.playback

import kotlin.math.abs

/**
 * Linked four-phase intersample guard. A symmetric 12-tap detector needs six future
 * samples. Delay PCM by those six frames plus a 4 ms gain ramp. The detector drops
 * immediately and holds longer than the ramp, so every tap of the gain average has
 * seen a peak by the time that peak is emitted. Independent of decoder chunk sizes.
 */
internal class AuroraLimiter(rate: Int, private val channels: Int) {
    private val ramp = maxOf(1, rate / 250)
    private val delay = ramp + LinkedLimiter.TAPS / 2
    private val ring = FloatArray((delay + 1) * channels)
    private val control = FloatArray(ramp) { 1f }
    private val release = 1f / (rate * 0.1f)
    private val holdTime = rate / 50
    // Sliding minimum includes peaks that are slightly smaller than an earlier one.
    // A single resettable hold timer can release too soon during a sustained loud note.
    private val caps = FloatArray(holdTime + 1)
    private val timestamps = LongArray(caps.size)
    private var head = 0
    private var tail = 0
    private var clock = 0L
    private var envelope = 1f
    private var sum = ramp.toDouble()
    private var gainIndex = 0
    private var cursor = 0
    private var quietFrames = 0
    val output = FloatArray(channels)
    var appliedGain = 1f
        private set
    var pending = 0
        private set

    /** A null input advances the delay with silence on end of stream. */
    fun push(input: FloatArray?, offset: Int = 0): Boolean {
        var largest = 0f
        for (ch in 0 until channels) {
            val x = input?.get(offset + ch) ?: 0f
            ring[cursor + ch] = x
            largest = maxOf(largest, abs(x))
        }
        cursor += channels
        if (cursor == ring.size) cursor = 0
        quietFrames = if (largest < LinkedLimiter.SAFE_LEVEL) minOf(quietFrames + 1, LinkedLimiter.TAPS) else 0
        val peak = if (quietFrames == LinkedLimiter.TAPS) 0f else detect()
        val limit = if (peak > LinkedLimiter.CEILING) LinkedLimiter.CEILING / peak else 1f
        if (head != tail && clock - timestamps[head] >= holdTime) head = (head + 1) % caps.size
        if (limit < 1f) {
            while (head != tail) {
                val last = if (tail == 0) caps.lastIndex else tail - 1
                if (caps[last] < limit) break
                tail = last
            }
            caps[tail] = limit
            timestamps[tail] = clock
            tail = (tail + 1) % caps.size
        }
        clock++
        val ceiling = if (head == tail) 1f else caps[head]
        envelope = minOf(ceiling, envelope + (1f - envelope) * release)
        sum += envelope.toDouble() - control[gainIndex]
        control[gainIndex] = envelope
        if (++gainIndex == ramp) gainIndex = 0

        val ready = pending == delay
        if (ready) {
            val gain = (sum / ramp).toFloat()
            appliedGain = gain
            for (ch in 0 until channels) output[ch] = ring[cursor + ch] * gain
        } else pending++
        return ready
    }

    private fun detect(): Float {
        var start = cursor - LinkedLimiter.TAPS * channels
        if (start < 0) start += ring.size
        var peak = 0f
        for (ch in 0 until channels) {
            val pos = (start + (LinkedLimiter.TAPS / 2 - 1) * channels + ch) % ring.size
            peak = maxOf(peak, abs(ring[pos]))
            for (kernel in LinkedLimiter.phases) {
                var j = start + ch
                var y = 0f
                for (weight in kernel) {
                    y += weight * ring[j]
                    j += channels
                    if (j >= ring.size) j -= ring.size
                }
                peak = maxOf(peak, abs(y))
            }
        }
        return peak
    }

    fun drain(emit: (FloatArray) -> Unit) {
        repeat(delay) { if (push(null)) emit(output) }
        pending = 0
    }
}
