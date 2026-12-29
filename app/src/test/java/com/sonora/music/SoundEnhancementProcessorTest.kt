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
