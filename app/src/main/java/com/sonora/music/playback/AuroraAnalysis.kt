package com.sonora.music.playback

import kotlin.math.*

internal data class AuroraReading(
    val crestDb: Float, val noise: Float, val cutoffHz: Int, val correlation: Float,
    val harmonics: Float, val separation: Float, val deEssDb: Float, val gainDb: Float,
    val limiterDb: Float, val peakDb: Float, val transient: Float, val bass: Float,
)

internal fun amplitudeDb(x: Float) = 20f * log10(x.coerceAtLeast(0.000001f))
internal fun Float.unit() = coerceIn(0f, 1f)

/** Fast per-bin floor tracking and slower recording statistics, updated once per FFT hop. */
internal class AuroraAnalysis(private val spectrum: SpectralEngine) {
    private val floor = FloatArray(spectrum.lastBin + 1)
    private val smoothed = FloatArray(floor.size)
    private val region = IntArray(floor.size) { i ->
        val hz = i * spectrum.resolutionHz
        auroraNoiseEdges.indexOfLast { it <= hz }
    }
    private val total = FloatArray(8)
    private val residual = FloatArray(8)
    val hiss = FloatArray(8)
    private var lastWindow = 0
    private val hopSeconds = 0.25f / spectrum.resolutionHz
    private val slow = hopSeconds / 3f
    private var meanPower = 0f
    private var hopPower = 0f
    private var samples = 0
    private var clipped = 0
    var clippingRisk = 0f
    private var peak = 0f
    private var trebleShare = 0f
    var density = 0f
    var bandwidthLoss = 0f
    var cutoffHz = 0f
    var sibilance = 0f
    var noise = 0f
    var crestDb = 0f
    var peakDb = -120f

    fun push(left: Float, right: Float) {
        val level = max(abs(left), abs(right))
        hopPower += (left * left + right * right) * 0.5f
        if (level >= 0.999f) clipped++
        samples++
        peak = max(peak, level)
        if (lastWindow == spectrum.windowNumber) return
        lastWindow = spectrum.windowNumber
        total.fill(0f)
        residual.fill(0f)
        var power = 0f
        var high = 0f
        var speech = 0f
        var low = 0f
        var flux = 0f
        for (i in 1..spectrum.lastBin) {
            val p = spectrum.powerAt(i)
            val hz = i * spectrum.resolutionHz
            power += p
            if (hz in 4500f..10000f) high += p
            if (hz in 350f..4400f) speech += p
            if (hz < 250f) low += p
            val avg = smoothed[i]
            flux += max(0f, p - avg)
            smoothed[i] += (p - avg) * (hopSeconds / 0.06f)
            val b = region[i]
            if (b !in total.indices) continue
            total[b] += p
            // Slow upward tracking prevents onsets entering the noise estimate.
            floor[i] += (p - floor[i]) * (hopSeconds / if (p < floor[i]) 0.07f else 0.8f)
            val steady = (floor[i] * 2.8f / (avg + 1e-12f)).unit()
            val tonal = (avg / (smoothed[i-1] + smoothed.getOrElse(i+1) { 0f } + 1e-12f) - 0.8f).unit()
            residual[b] += min(p, floor[i] * 3f) * steady * (1f - tonal)
        }
        // Measure crest in the time domain so partially filled FFT windows do not bias it.
        meanPower += (hopPower / samples - meanPower) * if (meanPower == 0f) 1f else slow
        clippingRisk += ((clipped * 100f / samples).unit() - clippingRisk) * (hopSeconds / 0.35f)
        samples = 0
        clipped = 0
        hopPower = 0f
        peakDb = amplitudeDb(peak)
        crestDb = (peakDb - amplitudeDb(sqrt(meanPower))).coerceIn(0f, 48f)
        peak *= exp(-hopSeconds / 2f)
        if (power < 1e-9f) {
            hiss.fill(0f)
            sibilance = 0f
            noise = 0f
            return
        }
        density += (((14f - crestDb) / 9f).unit() - density) * slow
        val share = high / (high + speech + 0.00001f)
        trebleShare += (share - trebleShare) * (hopSeconds / 0.45f)
        val burst = ((share - trebleShare - 0.06f) * 3f).unit() * (high / 0.0005f).unit()
        sibilance += (burst - sibilance) * (hopSeconds / if (burst > sibilance) 0.008f else 0.11f).unit()
        var last = spectrum.lastBin
        val threshold = max(1e-10f, power * 0.00002f)
        while (last > 1 && smoothed[last] < threshold) last--
        val edge = last * spectrum.resolutionHz
        cutoffHz += (edge - cutoffHz) * if (cutoffHz == 0f) 1f else hopSeconds / 0.7f
        // Smooth a bandwidth estimate, not a codec identification. Bass-only passages
        // and bursts provide little evidence that high frequencies are missing.
        if (speech + high > low * 0.08f && flux < power * 0.8f) {
            bandwidthLoss += (((16000f - cutoffHz) / 8000f).unit() - bandwidthLoss) * slow
        }
        var sum = 0f
        for (b in total.indices) {
            val confidence = (residual[b] / (total[b] + 1e-10f)).unit()
            hiss[b] += (confidence - hiss[b]) * (hopSeconds / 0.1f)
            sum += hiss[b]
        }
        noise = sum / hiss.size
    }
}
