package com.sonora.music

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.sonora.music.core.AppSettings
import com.sonora.music.core.SoundEnhancementPreset
import com.sonora.music.core.SoundEnhancementSettings
import com.sonora.music.playback.SoundEnhancementProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

@OptIn(UnstableApi::class)
class SoundEnhancementProcessorTest {
    private val format = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT)

    private fun process(
        processor: SoundEnhancementProcessor,
        samples: ShortArray,
        configureAndFlush: Boolean = true,
    ): ShortArray {
        if (configureAndFlush) {
            assertEquals(format, processor.configure(format))
            processor.flush()
        }
        val input = ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (sample in samples) input.putShort(sample)
        input.flip()
        processor.queueInput(input)
        assertEquals(0, input.remaining())
        val output = processor.output
        assertTrue(output.remaining() == samples.size * 2)
        val result = ShortArray(samples.size)
        val littleEndian = output.order(ByteOrder.LITTLE_ENDIAN)
        for (i in result.indices) result[i] = littleEndian.short
        return result
    }

    @Test fun defaultsHidePlaylistNumbersAndKeepSoundEnhancementOff() {
        val defaults = AppSettings()
        assertFalse(defaults.showPlaylistNumbers)
        assertFalse(defaults.soundEnhancement.enabled)
        assertFalse(defaults.soundEnhancement.detailRestoration)
        assertFalse(defaults.soundEnhancement.hasActiveProcessing)
        assertEquals(SoundEnhancementPreset.CLARITY, defaults.soundEnhancement.preset)
        assertEquals(0, defaults.soundEnhancement.bassBoostPercent)
        assertEquals(0, defaults.soundEnhancement.clarityPercent)
    }

    @Test fun disabledProcessorIsBitExactPassThrough() {
        val processor = SoundEnhancementProcessor()
        val input = shortArrayOf(0, 1, -1, 32767, -32768, 1234, -4321, 9999)
        val output = process(processor, input)
        assertTrue(input.contentEquals(output))
    }

    @Test fun clarityPresetBoostsPresenceRelativeToBass() {
        val processor = SoundEnhancementProcessor(
            SoundEnhancementSettings(enabled = true, preset = SoundEnhancementPreset.CLARITY),
        )
        val low = sineAt(100.0, amplitude = 0.1)
        val high = sineAt(3200.0, amplitude = 0.1)
        val lowOut = process(processor, low)
        val highOut = process(processor, high)
        val lowRms = rms(lowOut, from = lowOut.size / 2)
        val highRms = rms(highOut, from = highOut.size / 2)
        assertTrue("expected presence boost, low=$lowRms high=$highRms", highRms > lowRms * 1.35)
    }

    @Test fun oldRecordingsPresetCutsRumbleAndAddsPresence() {
        val processor = SoundEnhancementProcessor(
            SoundEnhancementSettings(enabled = true, preset = SoundEnhancementPreset.OLD_RECORDINGS),
        )
        val rumble = sineAt(50.0, amplitude = 0.1)
        val presence = sineAt(3000.0, amplitude = 0.1)
        val rumbleOut = process(processor, rumble)
        val presenceOut = process(processor, presence)
        val rumbleRms = rms(rumbleOut, from = rumbleOut.size / 2)
        val presenceRms = rms(presenceOut, from = presenceOut.size / 2)
        assertTrue("expected rumble cut versus presence, rumble=$rumbleRms presence=$presenceRms", presenceRms > rumbleRms * 1.5)
    }

    @Test fun boostedSettingsStayBoundedAndCanBeDisabledLive() {
        val processor = SoundEnhancementProcessor(
            SoundEnhancementSettings(
                enabled = true,
                preset = SoundEnhancementPreset.BASS_BOOST,
                bassBoostPercent = 100,
                clarityPercent = 100,
            ),
        )
        val loud = sineAt(80.0, amplitude = 0.95)
        val processed = process(processor, loud)
        assertNotNull(processed)
        assertTrue(processed.any { it != 0.toShort() })
        assertFalse("soft limiter must not wrap around", processed.all { it == Short.MIN_VALUE || it == Short.MAX_VALUE })

        processor.updateSettings(SoundEnhancementSettings(enabled = false))
        // Allow the 30 ms transition to reach bit-exact bypass.
        val fade = process(processor, loud, configureAndFlush = false)
        assertTrue(fade.takeLast(2000) == loud.takeLast(2000))
        val bypassInput = shortArrayOf(11, -22, 33, -44, 555, -666)
        val bypass = process(processor, bypassInput, configureAndFlush = false)
        assertTrue(bypassInput.contentEquals(bypass))
    }

    @Test fun maximumBassKeepsLoudSineCleanAndStereoLinked() {
        val processor = SoundEnhancementProcessor(SoundEnhancementSettings(
            enabled = true, preset = SoundEnhancementPreset.BASS_BOOST, bassBoostPercent = 100,
        ))
        val out = process(processor, sineAt(50.0, 0.95))
        var sine = 0.0
        var cosine = 0.0
        var power = 0.0
        for (i in 2400 until 4800) {
            val x = out[i * 2] / 32768.0
            assertEquals(out[i * 2], out[i * 2 + 1])
            val angle = 2 * PI * 50 * i / 48000
            sine += x * sin(angle)
            cosine += x * kotlin.math.cos(angle)
            power += x * x
        }
        val fundamental = 2 * (sine * sine + cosine * cosine) / 2400
        assertTrue(fundamental > 100)
        assertTrue("Excessive distortion", sqrt((power - fundamental) / fundamental) < 0.005)
    }

    @Test fun zeroStrengthIsExactAndLiveChangesStartAtPreviousOutput() {
        val settings = SoundEnhancementSettings(enabled = true, strengthPercent = 0)
        val processor = SoundEnhancementProcessor(settings)
        val tone = sineAt(1750.0, 0.5)
        assertTrue(tone.contentEquals(process(processor, tone)))
        processor.updateSettings(settings.copy(strengthPercent = 100))
        val constant = ShortArray(4000) { 9000 }
        val changed = process(processor, constant, false)
        assertEquals(constant.first(), changed.first())
        assertTrue(changed.last() < 8500)
    }

    @Test fun hissControlAttenuatesQuietHighsAndPreservesLoudOnes() {
        val base = SoundEnhancementSettings(enabled = true, preset = SoundEnhancementPreset.OLD_RECORDINGS)
        fun ratio(level: Double): Double {
            val tone = sineAt(11000.0, level)
            fun measure(hiss: Boolean) = rms(process(
                SoundEnhancementProcessor(base.copy(hissReduction = hiss)), tone,
            ), tone.size * 3 / 4)
            return measure(true) / measure(false)
        }
        assertTrue(ratio(0.002) < 0.8)
        assertTrue(ratio(0.3) > 0.98)
    }

    @Test fun unsupportedPcmPassesThroughUnmodified() {
        val processor = SoundEnhancementProcessor(SoundEnhancementSettings(enabled = true))
        for (input in listOf(AudioProcessor.AudioFormat(96000, 2, C.ENCODING_PCM_FLOAT),
            AudioProcessor.AudioFormat(44100, 6, C.ENCODING_PCM_16BIT))) {
            processor.configure(input)
            processor.flush()
            val samples = ShortArray(120) { (it * 81).toShort() }
            assertTrue(samples.contentEquals(process(processor, samples, false)))
        }
    }

    @Test fun comparisonMatchesSteadyLevelWithoutChangingToneBalance() {
        val settings = SoundEnhancementSettings(enabled = true, preset = SoundEnhancementPreset.VOCALS)
        val processor = SoundEnhancementProcessor(settings)
        val chord = ShortArray(9600) { i ->
            val t = 2 * PI * (i / 2) / 48000
            (11000 * (sin(100 * t) + sin(1750 * t))).toInt().toShort()
        }
        val wet = process(processor, chord)
        repeat(30) { process(processor, chord, false) }
        processor.updateSettings(settings.copy(compareDry = true))
        val dry = process(processor, chord, false)
        val ratio = rms(dry, 4800) / rms(wet, 4800)
        assertTrue("Inconsistent comparison volume: $ratio", ratio in 0.97..1.03)
        val gain = rms(dry, 4800) / rms(chord, 4800)
        for (i in 4800 until dry.size) {
            assertEquals(chord[i] * gain, dry[i].toDouble(), 4.0)
        }
    }

    @Test fun multitoneAndRapidPresetChangesStayBoundedAtCommonSampleRates() {
        for (rate in listOf(44100, 48000, 96000, 192000)) {
            val processor = SoundEnhancementProcessor()
            processor.configure(AudioProcessor.AudioFormat(rate, 1, C.ENCODING_PCM_16BIT))
            processor.flush()
            val chord = ShortArray(rate / 10) { i ->
                val t = 2 * PI * i / rate
                (10800 * (sin(60 * t) + sin(3200 * t) + sin(9000 * t))).toInt().toShort()
            }
            for (preset in SoundEnhancementPreset.entries) {
                processor.updateSettings(SoundEnhancementSettings(
                    enabled = true, preset = preset, bassBoostPercent = 100, clarityPercent = 100,
                ))
                val out = process(processor, chord, false)
                assertTrue(out.all { kotlin.math.abs(it.toInt()) <= 32441 })
                assertTrue(rms(out, out.size / 2) > 0.05)
            }
        }
    }

    @Test fun queueInputDoesNotMutateCallerByteOrder() {
        val processor = SoundEnhancementProcessor(
            SoundEnhancementSettings(enabled = true, preset = SoundEnhancementPreset.CLARITY),
        )
        assertEquals(format, processor.configure(format))
        processor.flush()

        val samples = sineAt(1000.0, amplitude = 0.25)
        val input = ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (sample in samples) input.putShort(sample)
        input.flip()
        input.order(ByteOrder.BIG_ENDIAN)

        processor.queueInput(input)
        assertEquals(0, input.remaining())
        assertEquals(ByteOrder.BIG_ENDIAN, input.order())
        assertEquals(samples.size * 2, processor.output.remaining())
    }

    @Test fun detailRestorationSynthesizesUpperHarmonicsAndGatesNoiseFloor() {
        val processor = SoundEnhancementProcessor(
            SoundEnhancementSettings(enabled = false, detailRestoration = true),
        )
        val dullTone = sineAt(4000.0, amplitude = 0.25)
        // Warm up adaptive spectral envelopes before measuring steady-state harmonics.
        process(processor, dullTone)
        val out = process(processor, dullTone, configureAndFlush = false)
        val h2 = dftAmplitude(out, frequencyHz = 8000.0, rate = 48_000)
        assertTrue("expected synthesized 8 kHz harmonic for dull track, h2=$h2", h2 > 0.002 && h2 < 0.05)

        val quietProcessor = SoundEnhancementProcessor(
            SoundEnhancementSettings(enabled = false, detailRestoration = true),
        )
        val noiseFloor = sineAt(4000.0, amplitude = 0.001)
        process(quietProcessor, noiseFloor)
        val quietOut = process(quietProcessor, noiseFloor, configureAndFlush = false)
        val quietH2 = dftAmplitude(quietOut, frequencyHz = 8000.0, rate = 48_000)
        assertTrue("noise-floor gate should suppress exciter on quiet signal, quietH2=$quietH2", quietH2 < 0.0002)
    }

    @Test fun detailRestorationAdaptsMoreStronglyToDullTracksThanBrightTracks() {
        val dullProcessor = SoundEnhancementProcessor(
            SoundEnhancementSettings(enabled = false, detailRestoration = true),
        )
        val dull = sineAt(4000.0, amplitude = 0.2)
        repeat(6) { process(dullProcessor, dull, configureAndFlush = it == 0) }
        val dullOut = process(dullProcessor, dull, configureAndFlush = false)
        val dullH2 = dftAmplitude(dullOut, frequencyHz = 8000.0, rate = 48_000)

        val brightProcessor = SoundEnhancementProcessor(
            SoundEnhancementSettings(enabled = false, detailRestoration = true),
        )
        val frames = 4800
        val bright = ShortArray(frames * 2)
        for (i in 0 until frames) {
            val t = 2.0 * PI * i / 48_000.0
            val v = ((0.2 * sin(4000.0 * t) + 0.22 * sin(10_500.0 * t)) * 32767.0)
                .toInt().coerceIn(-32768, 32767).toShort()
            bright[i * 2] = v
            bright[i * 2 + 1] = v
        }
        repeat(6) { process(brightProcessor, bright, configureAndFlush = it == 0) }
        val brightOut = process(brightProcessor, bright, configureAndFlush = false)
        val brightH2 = dftAmplitude(brightOut, frequencyHz = 8000.0, rate = 48_000)

        assertTrue(
            "dull track should receive stronger 8 kHz restoration than already-bright track: dull=$dullH2 bright=$brightH2",
            dullH2 > brightH2 * 1.35,
        )
    }

    @Test fun detailRestorationWidensStereoMidHighsWithoutColoringMonoOrBass() {
        val processor = SoundEnhancementProcessor(
            SoundEnhancementSettings(enabled = false, detailRestoration = true),
        )
        // Mono signal (L == R) must stay strictly identical across L and R.
        val monoOut = process(processor, sineAt(1500.0, amplitude = 0.3))
        for (i in 0 until monoOut.size step 2) {
            assertEquals("mono input must remain bit-centered", monoOut[i], monoOut[i + 1])
        }

        // Compare Side/Mid gain at 1500 Hz (above 240 Hz widening crossover) vs 80 Hz (centered bass).
        fun stereoSideRatio(freqHz: Double): Double {
            val pMid = SoundEnhancementProcessor(SoundEnhancementSettings(enabled = false, detailRestoration = true))
            val pSide = SoundEnhancementProcessor(SoundEnhancementSettings(enabled = false, detailRestoration = true))
            val midIn = sineAt(freqHz, amplitude = 0.25)
            val sideIn = ShortArray(midIn.size) { idx -> if (idx % 2 == 0) midIn[idx] else (-midIn[idx]).toShort() }
            val midOut = process(pMid, midIn)
            val sideOut = process(pSide, sideIn)
            return rms(sideOut, sideOut.size / 2) / rms(midOut, midOut.size / 2)
        }
        val highMidSideGain = stereoSideRatio(1500.0)
        val lowBassSideGain = stereoSideRatio(80.0)
        assertTrue("expected mid-high stereo widening > 1.12x, got $highMidSideGain", highMidSideGain > 1.12)
        assertTrue(
            "expected bass widening ($lowBassSideGain) to stay well below mid-high widening ($highMidSideGain)",
            lowBassSideGain < highMidSideGain - 0.08,
        )
    }

    @Test fun detailRestorationCombinesSafelyWithEqAndDryCompare() {
        for (rate in listOf(44100, 48000, 96000, 192000)) {
            val processor = SoundEnhancementProcessor(
                SoundEnhancementSettings(
                    enabled = true,
                    detailRestoration = true,
                    preset = SoundEnhancementPreset.BASS_BOOST,
                    bassBoostPercent = 100,
                    clarityPercent = 100,
                ),
            )
            processor.configure(AudioProcessor.AudioFormat(rate, 2, C.ENCODING_PCM_16BIT))
            processor.flush()
            val frames = rate / 10
            val chord = ShortArray(frames * 2)
            for (i in 0 until frames) {
                val t = 2.0 * PI * i / rate
                val l = (10000 * (sin(60 * t) + sin(3200 * t) + sin(5000 * t))).toInt().toShort()
                val r = (10000 * (sin(60 * t) + sin(3200 * t) - 0.5 * sin(5000 * t))).toInt().toShort()
                chord[i * 2] = l
                chord[i * 2 + 1] = r
            }
            val out = process(processor, chord, configureAndFlush = false)
            assertTrue("combined DSP exceeded limiter ceiling at $rate Hz", out.all { kotlin.math.abs(it.toInt()) <= 32441 })
        }

        // Standalone detailRestoration also supports level-matched dry comparison.
        val settings = SoundEnhancementSettings(enabled = false, detailRestoration = true)
        val processor = SoundEnhancementProcessor(settings)
        val chord = ShortArray(9600) { i ->
            val t = 2 * PI * (i / 2) / 48000
            (10000 * (sin(200 * t) + sin(3500 * t))).toInt().toShort()
        }
        val wet = process(processor, chord)
        repeat(30) { process(processor, chord, false) }
        processor.updateSettings(settings.copy(compareDry = true))
        val dry = process(processor, chord, false)
        val ratio = rms(dry, 4800) / rms(wet, 4800)
        assertTrue("standalone restoration dry compare ratio out of range: $ratio", ratio in 0.95..1.05)
    }

    private fun dftAmplitude(stereoSamples: ShortArray, frequencyHz: Double, rate: Int): Double {
        val startFrame = stereoSamples.size / 4
        val totalFrames = stereoSamples.size / 2
        val count = totalFrames - startFrame
        var sinSum = 0.0
        var cosSum = 0.0
        for (f in startFrame until totalFrames) {
            val x = stereoSamples[f * 2].toDouble() / 32768.0
            val angle = 2.0 * PI * frequencyHz * f / rate
            sinSum += x * sin(angle)
            cosSum += x * kotlin.math.cos(angle)
        }
        return 2.0 * sqrt(sinSum * sinSum + cosSum * cosSum) / count.coerceAtLeast(1)
    }

    private fun sineAt(frequencyHz: Double, amplitude: Double): ShortArray {
        val frames = 4800
        val out = ShortArray(frames * 2)
        for (i in 0 until frames) {
            val value = (sin(2.0 * PI * frequencyHz * i / 48_000.0) * amplitude * 32767.0)
                .toInt().coerceIn(-32768, 32767).toShort()
            out[i * 2] = value
            out[i * 2 + 1] = value
        }
        return out
    }

    private fun rms(samples: ShortArray, from: Int): Double {
        var sum = 0.0
        var count = 0
        for (i in from until samples.size) {
            val v = samples[i].toDouble() / 32768.0
            sum += v * v
            count++
        }
        return sqrt(sum / count.coerceAtLeast(1))
    }
}
