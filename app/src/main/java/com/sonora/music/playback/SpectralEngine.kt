package com.sonora.music.playback

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Real-time 75%-overlap Hann STFT analysis + phase-vocoder harmonic synthesis engine.
 *
 * Runs with zero per-hop heap allocations on the audio thread and keeps the main dry path
 * at 0 samples latency by returning:
 * 1. Additive phase-vocoder high-frequency harmonics (>= 7.4 kHz) synthesized ONLY from
 *    prominent tonal peaks (never from broadband hiss/sibilance or polyphonic intermodulation).
 * 2. Continuous per-band decision-directed Ephraim-Malah / Wiener noise-reduction targets
 *    across four or eight treble bands using lower-quantile
 *    inter-harmonic noise-floor estimation so hiss is suppressed even while music plays.
 * 3. Smooth 4-band spectral balance envelopes (`bands[0..3]`), `missingAir`, `attack`, and
 *    `noiseActivity` for adaptive tonal shaping.
 */
internal class SpectralEngine(
    private val rate: Int,
    private val synthesizeHarmonics: Boolean,
    private val aurora: Boolean = false,
) {
    private val size = when {
        rate > 96000 -> 2048
        rate > 48000 -> 1024
        else -> 512
    }
    private val hop = size / 4
    private val half = size / 2
    private val mask = size - 1
    private val binHz = rate.toFloat() / size
    private val normScale = 1f / (0.75f * size * size)
    private val peakAmpScale = 3.2659863f / size // sqrt(32 / 3) / N for Hann window

    // Precomputed radix-2 FFT tables & Hann window
    private val reverse = IntArray(size) {
        Integer.reverse(it) ushr (32 - Integer.numberOfTrailingZeros(size))
    }
    private val cosine = FloatArray(size) { cos(2.0 * PI * it / size).toFloat() }
    private val sine = FloatArray(size) { sin(2.0 * PI * it / size).toFloat() }
    private val window = FloatArray(size) { 0.5f - 0.5f * cosine[it] }

    // Circular input & overlap-add output buffers (stereo)
    private val inL = FloatArray(size)
    private val inR = FloatArray(size)
    private val olaL = FloatArray(size)
    private val olaR = FloatArray(size)
    private var inCursor = 0
    private var olaCursor = 0
    private var hopCountdown = hop

    // Scratch FFT & per-bin analysis arrays
    private val fftRe = FloatArray(size)
    private val fftIm = FloatArray(size)
    private val specLr = FloatArray(half)
    private val specLi = FloatArray(half)
    private val specRr = FloatArray(half)
    private val specRi = FloatArray(half)
    private val binPower = FloatArray(half)
    // Read-only access for Aurora 2 after each completed analysis window.
    internal val windowNumber get() = framesSeen
    internal val resolutionHz get() = binHz
    internal val lastBin get() = kMaxAnalysis
    internal fun powerAt(bin: Int) = binPower[bin] * normScale

    private val prevBinPower = FloatArray(half)
    private val tonality = FloatArray(half)
    private val prevPhase = FloatArray(half)
    private val synthPhase = FloatArray(half)
    private val synthActive = BooleanArray(half)
    private val synthTouched = BooleanArray(half)
    private val synLr = FloatArray(half)
    private val synLi = FloatArray(half)
    private val synRr = FloatArray(half)
    private val synRi = FloatArray(half)
    private val scratchSort = FloatArray(half)

    // Selected harmonic peak scratch arrays (max 14 strongest peaks per hop)
    private val peakBins = IntArray(MAX_PEAKS)
    private val peakPowers = FloatArray(MAX_PEAKS)

    // Classic retains its four bands. Aurora uses narrower regions with decay protection.
    private val edges = if (aurora) auroraNoiseEdges else floatArrayOf(3200f, 5600f, 9200f, 14500f, 20000f)
    private val bandCount = edges.size - 1
    private val nrBandLowBin = IntArray(bandCount)
    private val nrBandHighBin = IntArray(bandCount)
    private val nrNoiseFloor = FloatArray(bandCount)
    private val nrPrevGain = FloatArray(bandCount) { 1f }
    private val nrPrevGamma = FloatArray(bandCount) { 1f }
    private val decayPeak = FloatArray(bandCount)
    private val decay = kotlin.math.exp(-hop / (rate * 0.22f))
    val nrAttenuation = FloatArray(bandCount)

    // Outputs consumed by AdaptiveEnhancer
    val bands = FloatArray(4)
    private val bandPowers = FloatArray(4)
    var missingAir = 0f
        private set
    var attack = false
        private set
    var noiseActivity = 0f
        private set
    var harmonicLeft = 0f
        private set
    var harmonicRight = 0f
        private set

    private var lastAir = 0f
    private var framesSeen = 0

    // Frequency bin limits
    private val kMaxAnalysis = minOf(half - 2, (20000f / binHz).toInt())
    private val kCarrierMin = maxOf(6, (3000f / binHz).toInt())
    private val kCarrierMax = minOf(half - 6, (7400f / binHz).toInt())
    private val kAirMin = maxOf(kCarrierMax + 1, (8500f / binHz).toInt())
    private val kAirMax = minOf(half - 2, (18000f / binHz).toInt())
    private val kOutMin = maxOf(8, (7400f / binHz).toInt())
    private val kOutMax = minOf(half - 4, (minOf(19000f, rate * 0.44f) / binHz).toInt())

    init {
        for (b in nrAttenuation.indices) {
            val lo = maxOf(2, (edges[b] / binHz).toInt())
            val upper = if (aurora || b == bandCount - 1) minOf(edges[b + 1], rate * 0.46f) else edges[b + 1]
            val hi = minOf(half - 2, (upper / binHz).toInt())
            nrBandLowBin[b] = lo
            nrBandHighBin[b] = maxOf(lo, hi)
        }
    }

    /**
     * Feeds one stereo sample frame and outputs the current overlap-added harmonic restoration
     * sample in [harmonicLeft] and [harmonicRight].
     */
    fun push(l: Float, r: Float, detailScale: Float, noiseStrength: Float) {
        harmonicLeft = olaL[olaCursor]
        harmonicRight = olaR[olaCursor]
        olaL[olaCursor] = 0f
        olaR[olaCursor] = 0f
        olaCursor = (olaCursor + 1) and mask

        inL[inCursor] = l
        inR[inCursor] = r
        inCursor = (inCursor + 1) and mask

        if (--hopCountdown != 0) return
        hopCountdown = hop
        analyzeAndSynthesize(detailScale, noiseStrength)
    }

    private fun analyzeAndSynthesize(detailScale: Float, noiseStrength: Float) {
        framesSeen++
        // 1. Windowed stereo-packed forward FFT: z[n] = w[n] * (L[n] + i * R[n])
        var maxAbs = 0f
        for (i in 0 until size) {
            val j = (inCursor + i) and mask
            val wl = inL[j] * window[i]
            val wr = inR[j] * window[i]
            val a = kotlin.math.abs(wl)
            val b = kotlin.math.abs(wr)
            if (a > maxAbs) maxAbs = a
            if (b > maxAbs) maxAbs = b
            val rev = reverse[i]
            fftRe[rev] = wl
            fftIm[rev] = wr
        }

        // Exact silence fast path: zero everything cleanly so silent buffers produce exact 0f.
        if (maxAbs < 1e-9f) {
            for (i in bands.indices) bands[i] *= 0.7f
            missingAir *= 0.7f
            attack = false
            noiseActivity *= 0.7f
            for (b in nrAttenuation.indices) {
                decayPeak[b] *= decay
                nrNoiseFloor[b] *= 0.8f
                nrAttenuation[b] = 0f
                nrPrevGain[b] = 1f
                nrPrevGamma[b] = 1f
            }
            binPower.fill(0f)
            prevBinPower.fill(0f)
            synthActive.fill(false)
            return
        }

        transform(inverse = false)

        // 2. Unpack L[k] and R[k] via conjugate symmetry & accumulate band energies
        bandPowers.fill(0f)
        var carrierPower = 0f
        var airPower = 0f
        for (k in 1..kMaxAnalysis) {
            val m = size - k
            val zr = fftRe[k]
            val zi = fftIm[k]
            val mr = fftRe[m]
            val mi = fftIm[m]
            val lr = 0.5f * (zr + mr)
            val li = 0.5f * (zi - mi)
            val rr = 0.5f * (zi + mi)
            val ri = 0.5f * (mr - zr)
            specLr[k] = lr
            specLi[k] = li
            specRr[k] = rr
            specRi[k] = ri
            // Stereo-linked bin power (sum of both channels + symmetric conjugate weight)
            val p = (lr * lr + li * li + rr * rr + ri * ri) * 2f
            binPower[k] = p

            val hz = k * binHz
            val band = when {
                hz < 180f -> 0
                hz < 500f -> 1
                hz < 4500f -> 2
                else -> 3
            }
            bandPowers[band] += p
            if (k in kCarrierMin..kCarrierMax) {
                carrierPower += p
            } else if (k in kAirMin..kAirMax) {
                airPower += p
            }
        }

        for (i in bands.indices) {
            val rms = sqrt(bandPowers[i] * normScale)
            bands[i] += (rms - bands[i]) * if (rms > bands[i]) 0.08f else 0.022f
        }

        val carrier = sqrt(carrierPower * normScale)
        val air = sqrt(airPower * normScale)
        attack = air > 2.2f * lastAir + 0.0005f
        lastAir = air

        // 3. Per-bin peak-prominence tonality mask across 2.5 kHz .. 20 kHz
        val kTonMin = maxOf(6, (2500f / binHz).toInt())
        val kTonMax = minOf(kMaxAnalysis, half - 6)
        for (k in kTonMin..kTonMax) {
            val bg = (
                binPower[k - 5] + binPower[k - 4] + binPower[k - 3] +
                    binPower[k + 3] + binPower[k + 4] + binPower[k + 5]
                ) * (1f / 6f)
            val prominence = binPower[k] / (bg + 1e-12f)
            tonality[k] = ((prominence - 2.8f) / 6.0f).coerceIn(0f, 1f)
        }

        // Compute missingAir (only driven by tonal carrier content so hiss never triggers lift)
        val gate = ((carrier - 0.0025f) / 0.014f).coerceIn(0f, 1f)
        val rollOff = (1f - air / (0.55f * carrier + 1e-6f)).coerceIn(0f, 1f)
        missingAir += (gate * rollOff - missingAir) * if (attack || rollOff < missingAir) 0.30f else 0.06f

        // 4. Continuous multiband Ephraim-Malah / Wiener noise floor & attenuation estimation
        updateNoiseReduction(noiseStrength)

        // 5. Phase-vocoder tonal harmonic bandwidth extension (Sony DSEE / SBR style)
        if (synthesizeHarmonics && detailScale > 0.001f && missingAir > 0.01f && !attack &&
            rate >= 32000 && kOutMax > kOutMin && framesSeen >= 2
        ) {
            synthesizeTonalHarmonics(detailScale)
        } else {
            synthActive.fill(false)
        }

        // Save power & phase for next hop's instantaneous-frequency estimation
        for (k in kCarrierMin..kCarrierMax) {
            prevBinPower[k] = binPower[k]
            prevPhase[k] = coherentPhase(k)
        }
    }

    private fun updateNoiseReduction(noiseStrength: Float) {
        var totalNoiseActivity = 0f
        var activeBands = 0
        for (b in nrAttenuation.indices) {
            val lo = nrBandLowBin[b]
            val hi = nrBandHighBin[b]
            val count = hi - lo + 1
            if (count < 4) {
                nrAttenuation[b] = 0f
                continue
            }
            activeBands++
            var bandTotalMs = 0f
            var bandTonalMs = 0f
            var bandDiffuseMs = 0f
            for (i in 0 until count) {
                val k = lo + i
                val ms = binPower[k] * normScale
                scratchSort[i] = ms
                bandTotalMs += ms
                val t = tonality[k]
                bandTonalMs += ms * t
                bandDiffuseMs += ms * (1f - t)
            }

            // Sort band bin powers to measure the inter-harmonic diffuse floor (15th..65th percentile).
            // For pure tonal signals with no hiss, 85%+ of bins are 0, so quantileMean == 0 exactly.
            insertionSort(scratchSort, count)
            val qLo = (count * 15) / 100
            val qHi = maxOf(qLo + 1, (count * 65) / 100)
            var qSum = 0f
            for (i in qLo until qHi) qSum += scratchSort[i]
            val quantileMean = qSum / (qHi - qLo)
            val estimatedNoiseMs = minOf(bandDiffuseMs, quantileMean * count * 1.70f)

            val tonalShare = bandTonalMs / (bandTotalMs + 1e-15f)
            val bandNoiseRms = sqrt(estimatedNoiseMs)
            // Only treat low-to-moderate level broadband floors (< -35 dBFS per band) as hiss,
            // never loud cymbals or dense broadband music.
            val levelGate = (1f - (bandNoiseRms - 0.0055f) / 0.011f).coerceIn(0f, 1f)
            // Do not learn a fading musical tail as stationary noise. Limit suppression
            // until the band has settled, then release slowly back towards the floor.
            val stationary = if (aurora) {
                decayPeak[b] = maxOf(bandTotalMs, decayPeak[b] * decay)
                (bandTotalMs / (decayPeak[b] * 0.45f + 1e-14f)).coerceIn(0f, 1f)
            } else 1f
            val targetFloor = estimatedNoiseMs * levelGate * stationary

            if (nrNoiseFloor[b] == 0f && framesSeen <= 2) {
                nrNoiseFloor[b] = targetFloor
            } else if (targetFloor < nrNoiseFloor[b]) {
                nrNoiseFloor[b] += (targetFloor - nrNoiseFloor[b]) * 0.22f
            } else if (!attack && tonalShare < 0.65f && levelGate > 0.05f) {
                val rateUp = if (tonalShare < 0.25f) 0.045f else 0.012f
                nrNoiseFloor[b] += (targetFloor - nrNoiseFloor[b]) * rateUp
            }

            val floorMs = nrNoiseFloor[b]
            if (floorMs < 1e-11f || bandTotalMs < 1e-11f) {
                nrPrevGain[b] = 1f
                nrPrevGamma[b] = 1f
                nrAttenuation[b] = 0f
                continue
            }

            // Decision-directed a-priori SNR (Ephraim-Malah):
            // Protects tonal musical energy while continuously suppressing diffuse stationary hiss.
            val gamma = (bandTotalMs / (floorMs + 1e-15f)).coerceIn(0.1f, 1000f)
            val prevContribution = nrPrevGain[b] * nrPrevGain[b] * nrPrevGamma[b]
            val instantaneousSnr = maxOf(gamma - 1f, 0f)
            val xi = (0.90f * prevContribution + 0.10f * instantaneousSnr).coerceAtLeast(0f)
            val wienerGain = (xi / (xi + 1f)).coerceIn(0.08f, 1f)

            // Extra tonal protection: if > 55% of the band is narrow harmonic peaks, keep the band clean.
            val tonalProtect = ((tonalShare - 0.40f) / 0.35f).coerceIn(0f, 1f)
            val protectedGain = wienerGain + (1f - wienerGain) * tonalProtect
            val bandNoisePresence = ((1f - protectedGain) * levelGate).coerceIn(0f, 1f)
            totalNoiseActivity += bandNoisePresence

            if (noiseStrength > 0.001f) {
                val maxAtten = (0.62f * sqrt(noiseStrength) + 0.24f * noiseStrength).coerceAtMost(0.86f)
                val atten = (bandNoisePresence * maxAtten * stationary).coerceIn(0f, maxAtten)
                nrAttenuation[b] = if (attack) atten * 0.25f else atten
                nrPrevGain[b] = 1f - nrAttenuation[b]
            } else {
                nrAttenuation[b] = 0f
                nrPrevGain[b] = protectedGain
            }
            nrPrevGamma[b] = gamma
        }
        val avgNoise = if (activeBands > 0) totalNoiseActivity / activeBands else 0f
        noiseActivity += (avgNoise - noiseActivity) * if (avgNoise < noiseActivity) 0.25f else 0.08f
    }

    private fun synthesizeTonalHarmonics(detailScale: Float) {
        // Pick up to MAX_PEAKS strongest prominent tonal peaks in 3.0–7.4 kHz.
        var peakCount = 0
        for (k in kCarrierMin..kCarrierMax) {
            val p = binPower[k]
            if (p < binPower[k - 1] || p < binPower[k + 1]) continue
            if (tonality[k] < 0.35f) continue
            // Reject peaks sitting inside noise floor
            val peakRms = sqrt(p * normScale)
            if (peakRms < 0.0018f) continue

            if (peakCount < MAX_PEAKS) {
                peakBins[peakCount] = k
                peakPowers[peakCount] = p
                peakCount++
            } else {
                var minIdx = 0
                var minVal = peakPowers[0]
                for (i in 1 until MAX_PEAKS) {
                    if (peakPowers[i] < minVal) {
                        minVal = peakPowers[i]
                        minIdx = i
                    }
                }
                if (p > minVal) {
                    peakBins[minIdx] = k
                    peakPowers[minIdx] = p
                }
            }
        }

        if (peakCount == 0) {
            synthActive.fill(false)
            return
        }

        synLr.fill(0f)
        synLi.fill(0f)
        synRr.fill(0f)
        synRi.fill(0f)
        synthTouched.fill(false)
        var anyStamped = false

        // Because only high-tonality peaks are transposed, hiss is never copied upward;
        // apply only a gentle relaxation when background noise is elevated.
        val noiseSuppress = (1f - 0.30f * noiseActivity).coerceIn(0.70f, 1f)

        for (i in 0 until peakCount) {
            val k = peakBins[i]
            val p = peakPowers[i]
            val ton = tonality[k]

            // Exact fractional bin estimation: phase vocoder when steady, parabolic log-mag on onset.
            val curPhase = coherentPhase(k)
            val steady = prevBinPower[k] > 0.25f * p && prevBinPower[k] < 4f * p
            val frac = if (steady) {
                val deltaObs = wrapPi(curPhase - prevPhase[k])
                val expected = (0.5 * PI * k).toFloat()
                val dev = wrapPi(deltaObs - expected)
                ((2f / PI.toFloat()) * dev).coerceIn(-0.5f, 0.5f)
            } else {
                val lp = ln(binPower[k - 1] + 1e-15f)
                val cp = ln(p + 1e-15f)
                val rp = ln(binPower[k + 1] + 1e-15f)
                val denom = lp - 2f * cp + rp
                if (denom < -1e-6f) (0.5f * (lp - rp) / denom).coerceIn(-0.5f, 0.5f) else 0f
            }
            val kTrue = k + frac

            // Exact per-channel peak sinusoidal amplitude via 3-bin Parseval sum
            val eL = specLr[k - 1] * specLr[k - 1] + specLi[k - 1] * specLi[k - 1] +
                specLr[k] * specLr[k] + specLi[k] * specLi[k] +
                specLr[k + 1] * specLr[k + 1] + specLi[k + 1] * specLi[k + 1]
            val eR = specRr[k - 1] * specRr[k - 1] + specRi[k - 1] * specRi[k - 1] +
                specRr[k] * specRr[k] + specRi[k] * specRi[k] +
                specRr[k + 1] * specRr[k + 1] + specRi[k + 1] * specRi[k + 1]
            val ampL = sqrt(eL) * peakAmpScale
            val ampR = sqrt(eR) * peakAmpScale
            val ampMax = maxOf(ampL, ampR)

            // Smooth noise-floor gate: exact 0 below 0.0028 amplitude (~ -51 dBFS)
            val ampGate = ((ampMax - 0.0028f) / 0.012f).coerceIn(0f, 1f)
            if (ampGate <= 0f) continue

            val phaseL = atan2(specLi[k], specLr[k])
            val phaseR = atan2(specRi[k], specRr[k])
            val deltaLR = wrapPi(phaseR - phaseL)

            if (aurora && !steady) continue
            val commonWeight = detailScale * missingAir * ampGate * ton * noiseSuppress

            // 2nd harmonic (natural octave sheen: 3.7–7.4 kHz -> 7.4–14.8 kHz)
            val h2Bin = 2f * kTrue
            val h2Center = h2Bin.roundToInt()
            if (h2Center in kOutMin..kOutMax) {
                val h2Hz = h2Bin * binHz
                val tilt2 = (7400f / h2Hz).pow(1.35f).coerceIn(0.18f, 1.0f)
                val g2 = 0.145f * commonWeight * tilt2 * vacancy(h2Center, p)
                val basePhase = advanceSynthPhase(h2Center, h2Bin, curPhase * 2f)
                synthTouched[h2Center] = true
                stampHannSinusoid(h2Bin, h2Center, ampL * g2, basePhase, synLr, synLi)
                stampHannSinusoid(h2Bin, h2Center, ampR * g2, basePhase + deltaLR, synRr, synRi)
                anyStamped = true
            }

            // Subtle 3rd harmonic (air extension: 3.5–6.3 kHz -> 10.5–18.9 kHz, ~11 dB below 2nd)
            val h3Bin = 3f * kTrue
            val h3Center = h3Bin.roundToInt()
            if (h3Center in maxOf(kOutMin, (10500f / binHz).toInt())..kOutMax) {
                val h3Hz = h3Bin * binHz
                val tilt3 = (7400f / h3Hz).pow(1.65f).coerceIn(0.08f, 0.65f)
                val g3 = 0.042f * commonWeight * tilt3 * vacancy(h3Center, p)
                val basePhase = advanceSynthPhase(h3Center, h3Bin, curPhase * 3f)
                synthTouched[h3Center] = true
                stampHannSinusoid(h3Bin, h3Center, ampL * g3, basePhase, synLr, synLi)
                stampHannSinusoid(h3Bin, h3Center, ampR * g3, basePhase + deltaLR, synRr, synRi)
                anyStamped = true
            }
        }

        for (k in kOutMin..kOutMax) {
            if (!synthTouched[k]) synthActive[k] = false
        }

        if (!anyStamped) return

        // Pack stereo synthesized harmonics into one complex inverse FFT:
        // S[k] = HsL[k] + i * HsR[k], S[N - k] = conj(HsL[k]) + i * conj(HsR[k])
        fftRe.fill(0f)
        fftIm.fill(0f)
        val lo = maxOf(1, kOutMin - 2)
        val hi = minOf(half - 1, kOutMax + 2)
        for (k in lo..hi) {
            val lr = synLr[k]
            val li = synLi[k]
            val rr = synRr[k]
            val ri = synRi[k]
            if (lr == 0f && li == 0f && rr == 0f && ri == 0f) continue
            fftRe[k] = lr - ri
            fftIm[k] = li + rr
            val m = size - k
            fftRe[m] = lr + ri
            fftIm[m] = rr - li
        }

        transform(inverse = true)

        // Overlap-add with synthesis Hann window; COLA for 75% Hann² overlap is exactly 1.5
        val olaScale = 1f / 1.5f
        for (i in 0 until size) {
            val w = window[i] * olaScale
            val idx = (olaCursor + i) and mask
            olaL[idx] += fftRe[i] * w
            olaR[idx] += fftIm[i] * w
        }
    }

    // Avoid doubling an existing partial or adding energy into a busy treble region.
    private fun vacancy(center: Int, carrierPower: Float): Float {
        if (!aurora) return 1f
        val existing = binPower[center - 1] + binPower[center] + binPower[center + 1]
        return (1f - 6f * sqrt(existing / (carrierPower + 1e-12f))).coerceIn(0f, 1f)
    }

    private fun advanceSynthPhase(centerBin: Int, exactBin: Float, initPhase: Float): Float {
        val next = if (synthActive[centerBin]) {
            wrapPi(synthPhase[centerBin] + (0.5 * PI * exactBin).toFloat())
        } else {
            synthActive[centerBin] = true
            wrapPi(initPhase)
        }
        synthPhase[centerBin] = next
        return next
    }

    /**
     * Stamps the exact analytical DFT of `amp * w[n] * cos(2π * exactBin * n / N + phase)`
     * across the 5 bins `[centerBin - 2 .. centerBin + 2]` (< -60 dB sidelobe leakage).
     * Normalized without the `N` factor so it cancels directly with unnormalized IFFT.
     */
    private fun stampHannSinusoid(
        exactBin: Float,
        centerBin: Int,
        amp: Float,
        phase: Float,
        outRe: FloatArray,
        outIm: FloatArray,
    ) {
        if (amp <= 1e-7f) return
        val halfAmp = 0.5f * amp
        val piF = PI.toFloat()
        for (j in (centerBin - 2)..(centerBin + 2)) {
            if (j <= 0 || j >= half) continue
            val d = j - exactBin
            val kernel = 0.5f * sinc(d) + 0.25f * sinc(d - 1f) + 0.25f * sinc(d + 1f)
            val mag = halfAmp * kernel
            val ang = phase - piF * d
            outRe[j] += mag * cos(ang.toDouble()).toFloat()
            outIm[j] += mag * sin(ang.toDouble()).toFloat()
        }
    }

    private fun coherentPhase(k: Int): Float {
        val sumR = specLr[k] + specRr[k]
        val sumI = specLi[k] + specRi[k]
        val diffR = specLr[k] - specRr[k]
        val diffI = specLi[k] - specRi[k]
        return if (sumR * sumR + sumI * sumI >= diffR * diffR + diffI * diffI) {
            atan2(sumI, sumR)
        } else {
            atan2(diffI, diffR)
        }
    }

    private fun transform(inverse: Boolean) {
        if (inverse) {
            // Bit-reversal permutation for inverse FFT
            for (i in 0 until size) {
                val r = reverse[i]
                if (i < r) {
                    val tr = fftRe[i]; fftRe[i] = fftRe[r]; fftRe[r] = tr
                    val ti = fftIm[i]; fftIm[i] = fftIm[r]; fftIm[r] = ti
                }
            }
        }
        val sign = if (inverse) -1f else 1f
        var length = 2
        while (length <= size) {
            val halfLen = length / 2
            val step = size / length
            var start = 0
            while (start < size) {
                var k = 0
                for (i in start until start + halfLen) {
                    val j = i + halfLen
                    val c = cosine[k]
                    val s = sine[k] * sign
                    val real = fftRe[j] * c + fftIm[j] * s
                    val imag = fftIm[j] * c - fftRe[j] * s
                    fftRe[j] = fftRe[i] - real
                    fftIm[j] = fftIm[i] - imag
                    fftRe[i] += real
                    fftIm[i] += imag
                    k += step
                }
                start += length
            }
            length *= 2
        }
    }

    private companion object {
        const val MAX_PEAKS = 14

        fun sinc(x: Float): Float {
            if (kotlin.math.abs(x) < 1e-5f) return 1f
            val px = PI * x
            return (sin(px) / px).toFloat()
        }

        fun wrapPi(angle: Float): Float {
            val twoPi = (2.0 * PI).toFloat()
            val pi = PI.toFloat()
            var a = (angle + pi) % twoPi
            if (a < 0f) a += twoPi
            return a - pi
        }

        fun insertionSort(arr: FloatArray, count: Int) {
            for (i in 1 until count) {
                val v = arr[i]
                var j = i - 1
                while (j >= 0 && arr[j] > v) {
                    arr[j + 1] = arr[j]
                    j--
                }
                arr[j + 1] = v
            }
        }
    }
}
