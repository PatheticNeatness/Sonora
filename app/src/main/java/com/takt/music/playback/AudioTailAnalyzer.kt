package com.takt.music.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

enum class AudioTailKind {
    NONE,
    SILENCE,
    WHITE_NOISE,
}

data class TailNoiseOverlay(
    /** Normalized [0f..1f] position where the detected silence/white-noise tail starts, or null. */
    val startFraction: Float? = null,
    /** Normalized [0f..1f] end of the highlighted tail segment. */
    val endFraction: Float = 1f,
    val kind: AudioTailKind = AudioTailKind.NONE,
    /** True while the active playhead is currently inside detected silence or white noise. */
    val activeNow: Boolean = false,
    /** True when the start boundary came from proactive local-file tail pre-scanning. */
    val preScanned: Boolean = false,
) {
    val hasHighlight: Boolean
        get() = kind != AudioTailKind.NONE && startFraction != null && endFraction > startFraction + 0.004f
}

data class LiveTailSnapshot(
    val kind: AudioTailKind = AudioTailKind.NONE,
    val consecutiveMs: Long = 0L,
    val rmsDb: Float = -120f,
    val lag1Correlation: Float = 1f,
)

data class ScannedAudioTail(
    val tailStartMs: Long,
    val durationMs: Long,
    val kind: AudioTailKind,
)

internal data class TailWindowMetrics(
    val kind: AudioTailKind,
    val rmsDb: Float,
    val lag1Correlation: Float,
    val zeroCrossingRate: Float,
    val crestFactor: Float,
)

internal data class ClassifiedTailWindow(
    val startMs: Long,
    val durationMs: Long,
    val kind: AudioTailKind,
)

/** Require agreement across channels. A mono downmix can cancel audible stereo material. */
internal class TailWindow(val size: Int, channels: Int) {
    val samples = Array(channels) { FloatArray(size) }
    private val previous = arrayOfNulls<Float>(channels)

    fun reset() = previous.fill(null)

    fun classify(count: Int = size): TailWindowMetrics {
        fun channel(i: Int): TailWindowMetrics =
            classifyPcmWindow(samples[i], count, previous[i]).also { previous[i] = it.rmsDb }

        val left = channel(0)
        if (samples.size == 1) return left
        val right = channel(1)
        val louder = if (left.rmsDb >= right.rmsDb) left else right
        return if (left.kind == right.kind) louder else louder.copy(kind = AudioTailKind.NONE)
    }
}

/**
 * Classifies a ~50 ms mono sample window (already subsampled to ~44.1–48 kHz) as musical signal,
 * digital silence, or steady broadband white noise / tape hiss.
 *
 * Distinguishes tonal quiet music (high sample-to-sample correlation rho1 > 0.65, low ZCR)
 * from broadband noise / vinyl hiss (low rho1 < 0.45, high ZCR > 0.18, steady envelope).
 */
internal fun classifyPcmWindow(
    monoSamples: FloatArray,
    count: Int,
    previousRmsDb: Float? = null,
): TailWindowMetrics {
    if (count < 16) {
        return TailWindowMetrics(AudioTailKind.NONE, -120f, 1f, 0f, 1f)
    }
    var mean = 0.0
    for (i in 0 until count) mean += monoSamples[i]
    mean /= count

    var energy = 0.0
    var lag1Sum = 0.0
    var peak = 0.0
    var zeroCrossings = 0
    var prev = monoSamples[0] - mean
    energy += prev * prev
    peak = abs(prev)
    for (i in 1 until count) {
        val x = monoSamples[i] - mean
        energy += x * x
        lag1Sum += x * prev
        val ax = abs(x)
        if (ax > peak) peak = ax
        if ((x >= 0.0 && prev < 0.0) || (x < 0.0 && prev >= 0.0)) {
            zeroCrossings++
        }
        prev = x
    }

    val rms = sqrt(energy / count)
    val rmsDb = (20.0 * log10(rms + 1e-10)).toFloat()
    if (rmsDb < AudioTailAnalyzer.SILENCE_THRESHOLD_DB) {
        return TailWindowMetrics(
            kind = AudioTailKind.SILENCE,
            rmsDb = rmsDb,
            lag1Correlation = 0f,
            zeroCrossingRate = 0f,
            crestFactor = 1f,
        )
    }

    val lag1 = (lag1Sum / (energy + 1e-15)).toFloat().coerceIn(-1f, 1f)
    val zcr = zeroCrossings.toFloat() / (count - 1).coerceAtLeast(1)
    val crest = (peak / (rms + 1e-10)).toFloat()
    val rmsStable = previousRmsDb == null || abs(rmsDb - previousRmsDb) <= AudioTailAnalyzer.LOUD_NOISE_MAX_DRIFT_DB

    val isQuietBroadbandNoise = rmsDb <= AudioTailAnalyzer.QUIET_NOISE_MAX_DB &&
        lag1 < AudioTailAnalyzer.QUIET_NOISE_MAX_LAG1 &&
        zcr > AudioTailAnalyzer.QUIET_NOISE_MIN_ZCR &&
        crest < 7.5f

    val isLoudSteadyWhiteNoise = rmsDb <= AudioTailAnalyzer.LOUD_NOISE_MAX_DB &&
        lag1 < AudioTailAnalyzer.LOUD_NOISE_MAX_LAG1 &&
        zcr > AudioTailAnalyzer.LOUD_NOISE_MIN_ZCR &&
        crest < 5.5f &&
        rmsStable

    val kind = if (isQuietBroadbandNoise || isLoudSteadyWhiteNoise) {
        AudioTailKind.WHITE_NOISE
    } else {
        AudioTailKind.NONE
    }

    return TailWindowMetrics(
        kind = kind,
        rmsDb = rmsDb,
        lag1Correlation = lag1,
        zeroCrossingRate = zcr,
        crestFactor = crest,
    )
}

/**
 * Finds the start of a contiguous trailing silence / white-noise tail from chronological windows
 * covering the end of a track, tolerating isolated single-window vinyl pops/clicks.
 */
internal fun findTrailingTail(
    windows: List<ClassifiedTailWindow>,
    totalDurationMs: Long,
    minTailDurationMs: Long = AudioTailAnalyzer.MIN_SCANNED_TAIL_MS,
): ScannedAudioTail? {
    if (windows.isEmpty() || totalDurationMs < AudioTailAnalyzer.MIN_TRACK_DURATION_FOR_TAIL_MS) return null
    val earliestAllowedMs = maxOf(10_000L, (totalDurationMs * 0.55).toLong())

    var idx = windows.lastIndex
    var tailStartIdx = -1
    var whiteNoiseWindows = 0
    var silenceWindows = 0

    while (idx >= 0) {
        val w = windows[idx]
        if (w.kind != AudioTailKind.NONE) {
            tailStartIdx = idx
            if (w.kind == AudioTailKind.WHITE_NOISE) whiteNoiseWindows++ else silenceWindows++
            idx--
            continue
        }
        // Tolerate a single brief impulse (e.g. vinyl pop <= 60 ms) surrounded by continuous tail noise/silence.
        val hasTailBefore = idx >= 2 &&
            windows[idx - 1].kind != AudioTailKind.NONE &&
            windows[idx - 2].kind != AudioTailKind.NONE
        val hasTailAfter = tailStartIdx >= 0 && (windows.lastIndex - idx) >= 2
        if (hasTailBefore && hasTailAfter && w.durationMs <= 65L) {
            idx--
            continue
        }
        break
    }

    if (tailStartIdx < 0) return null
    val rawStartMs = windows[tailStartIdx].startMs
    val clampedStartMs = rawStartMs.coerceAtLeast(earliestAllowedMs)
    val tailSpanMs = totalDurationMs - clampedStartMs
    if (tailSpanMs < minTailDurationMs) return null

    val totalTailWindows = (whiteNoiseWindows + silenceWindows).coerceAtLeast(1)
    val dominantKind = if (whiteNoiseWindows >= 6 || whiteNoiseWindows.toFloat() / totalTailWindows >= 0.20f) {
        AudioTailKind.WHITE_NOISE
    } else {
        AudioTailKind.SILENCE
    }
    return ScannedAudioTail(
        tailStartMs = clampedStartMs,
        durationMs = totalDurationMs,
        kind = dominantKind,
    )
}

/**
 * Live read-only PCM analyzer plugged into [EnhancementAudioSink]. Counts frame-accurate durations
 * of continuous silence or white noise without altering audio samples or relying on ExoPlayer's
 * internal presentation timestamp offsets.
 */
internal class AudioTailAnalyzer(
    private val onSnapshot: (LiveTailSnapshot) -> Unit,
) {
    @Volatile
    var enabled: Boolean = false
        set(value) {
            val changed = field != value
            field = value
            if (!value && changed) {
                reset()
                onSnapshot(LiveTailSnapshot())
            }
        }

    private var sampleRate = 44_100
    private var channels = 2
    private var encoding = C.ENCODING_PCM_16BIT
    private var bytesPerFrame = 4
    private var stride = 1
    private var window = TailWindow(2_400, 2)
    private var windowFill = 0
    private var strideCounter = 0

    private var consecutiveMs = 0L
    private var consecutiveWhiteNoiseMs = 0L
    private var consecutiveSilenceMs = 0L
    private var briefGlitchCount = 0
    private var lastEmittedMs = -1L
    private var lastEmittedKind = AudioTailKind.NONE

    fun configure(format: AudioProcessor.AudioFormat) {
        sampleRate = format.sampleRate.coerceAtLeast(8_000)
        channels = format.channelCount.coerceIn(1, 2)
        encoding = format.encoding
        bytesPerFrame = format.bytesPerFrame.coerceAtLeast(1)
        // Subsample Hi-Res 88.2/96/192 kHz streams down to ~44.1–48 kHz so lag-1 autocorrelation
        // and ZCR remain sample-rate invariant across standard and Hi-Res audio.
        stride = (sampleRate / 44_100).coerceAtLeast(1)
        val effectiveRate = sampleRate / stride
        val targetSize = (effectiveRate / 20).coerceIn(256, 4_096) // ~50 ms window
        window = TailWindow(targetSize, channels)
        reset()
    }

    fun reset() {
        windowFill = 0
        strideCounter = 0
        window.reset()
        consecutiveMs = 0L
        consecutiveWhiteNoiseMs = 0L
        consecutiveSilenceMs = 0L
        briefGlitchCount = 0
        lastEmittedMs = -1L
        lastEmittedKind = AudioTailKind.NONE
    }

    fun analyze(buffer: ByteBuffer) {
        if (!enabled || !buffer.hasRemaining()) return
        val input = buffer.slice().order(ByteOrder.LITTLE_ENDIAN)
        val frames = input.remaining() / bytesPerFrame
        if (frames <= 0) return

        val effectiveRate = (sampleRate / stride).coerceAtLeast(1)
        val windowDurationMs = ((window.size * 1000L) / effectiveRate).coerceAtLeast(20L)

        for (frame in 0 until frames) {
            for (ch in 0 until channels) {
                val sample = readSample(input, encoding)
                if (strideCounter == 0) window.samples[ch][windowFill] = sample
            }
            if (strideCounter == 0) {
                windowFill++
                if (windowFill >= window.size) {
                    processWindow(windowDurationMs)
                    windowFill = 0
                }
            }
            strideCounter++
            if (strideCounter >= stride) strideCounter = 0
        }
    }

    private fun processWindow(windowDurationMs: Long) {
        val metrics = window.classify()

        if (metrics.kind != AudioTailKind.NONE) {
            briefGlitchCount = 0
            consecutiveMs += windowDurationMs
            if (metrics.kind == AudioTailKind.WHITE_NOISE) {
                consecutiveWhiteNoiseMs += windowDurationMs
            } else {
                consecutiveSilenceMs += windowDurationMs
            }
        } else if (consecutiveMs >= 300L && briefGlitchCount == 0 && metrics.rmsDb < -22f) {
            // Tolerate a single brief 50 ms click/pop inside an ongoing noise/silence tail.
            briefGlitchCount = 1
        } else {
            consecutiveMs = 0L
            consecutiveWhiteNoiseMs = 0L
            consecutiveSilenceMs = 0L
            briefGlitchCount = 0
        }

        val effectiveKind = when {
            consecutiveMs == 0L -> AudioTailKind.NONE
            consecutiveWhiteNoiseMs >= 200L || consecutiveWhiteNoiseMs >= consecutiveSilenceMs -> AudioTailKind.WHITE_NOISE
            else -> AudioTailKind.SILENCE
        }

        val kindChanged = effectiveKind != lastEmittedKind
        val progressedEnough = effectiveKind != AudioTailKind.NONE &&
            (lastEmittedMs < 0L || consecutiveMs - lastEmittedMs >= 150L)
        if (kindChanged || progressedEnough) {
            lastEmittedKind = effectiveKind
            lastEmittedMs = if (effectiveKind == AudioTailKind.NONE) -1L else consecutiveMs
            onSnapshot(
                LiveTailSnapshot(
                    kind = effectiveKind,
                    consecutiveMs = consecutiveMs,
                    rmsDb = metrics.rmsDb,
                    lag1Correlation = metrics.lag1Correlation,
                ),
            )
        }
    }

    private fun readSample(input: ByteBuffer, encoding: Int): Float = when (encoding) {
        C.ENCODING_PCM_16BIT -> input.short / 32768f
        C.ENCODING_PCM_24BIT -> ((input.get().toInt() and 255) or (input.short.toInt() shl 8)) / 8388608f
        C.ENCODING_PCM_32BIT -> input.int / 2147483648f
        else -> input.float.let { if (it.isFinite()) it.coerceIn(-4f, 4f) else 0f }
    }

    companion object {
        const val SILENCE_THRESHOLD_DB = -52f
        const val QUIET_NOISE_MAX_DB = -26f
        const val QUIET_NOISE_MAX_LAG1 = 0.45f
        const val QUIET_NOISE_MIN_ZCR = 0.18f
        const val LOUD_NOISE_MAX_DB = -14f
        const val LOUD_NOISE_MAX_LAG1 = 0.20f
        const val LOUD_NOISE_MIN_ZCR = 0.32f
        const val LOUD_NOISE_MAX_DRIFT_DB = 3.5f
        /** Ignore trailing silence/white noise that only begins within the final 9 seconds of a track. */
        const val END_IGNORE_WINDOW_MS = 9_000L
        const val MIN_SCANNED_TAIL_MS = END_IGNORE_WINDOW_MS
        const val MIN_TRACK_DURATION_FOR_TAIL_MS = 20_000L
    }
}
