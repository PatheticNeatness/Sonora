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
        val bypassInput = shortArrayOf(11, -22, 33, -44, 555, -666)
        val bypass = process(processor, bypassInput, configureAndFlush = false)
        assertTrue(bypassInput.contentEquals(bypass))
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
