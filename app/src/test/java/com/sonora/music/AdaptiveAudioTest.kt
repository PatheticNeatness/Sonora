package com.sonora.music

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import com.sonora.music.core.AdaptiveSound
import com.sonora.music.core.AppPrefsBackup
import com.sonora.music.core.EnhancementMode
import com.sonora.music.core.SoundEnhancementSettings
import com.sonora.music.playback.EnhancementAudioSink
import com.sonora.music.playback.SoundEnhancementProcessor
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.lang.reflect.Proxy
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

@OptIn(UnstableApi::class)
class AdaptiveAudioTest {
    private val full = AdaptiveSound(mode = EnhancementMode.FULL)
    private val detail = AdaptiveSound(mode = EnhancementMode.DETAIL)
    private val both = AdaptiveSound(mode = EnhancementMode.COMBINED)

    private fun render(
        sound: AdaptiveSound,
        input: FloatArray,
        eq: Boolean = false,
        block: Int = 1024,
    ): FloatArray {
        val p = SoundEnhancementProcessor(SoundEnhancementSettings(enabled = eq, adaptive = sound))
        p.configure(AudioProcessor.AudioFormat(48000, 1, C.ENCODING_PCM_FLOAT))
        p.flush(AudioProcessor.StreamMetadata.DEFAULT)
        val out = FloatArray(input.size)
        val buffer = ByteBuffer.allocateDirect(block * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (start in input.indices step block) {
            val end = minOf(start + block, input.size)
            buffer.clear()
            for (i in start until end) buffer.putFloat(input[i])
            buffer.flip()
            p.queueInput(buffer)
            assertFalse(buffer.hasRemaining())
            val data = p.output.order(ByteOrder.LITTLE_ENDIAN)
            assertEquals((end - start) * 4, data.remaining())
            for (i in start until end) out[i] = data.float
        }
        p.queueEndOfStream()
        assertTrue(p.isEnded)
        return out
    }

    private fun rms(x: FloatArray, start: Int = x.size / 2): Double {
        var sum = 0.0
        for (i in start until x.size) sum += x[i] * x[i]
        return sqrt(sum / (x.size - start))
    }

    private fun tone(hz: Double, level: Double = 0.1) = FloatArray(48000) {
        (level * sin(2 * PI * it * hz / 48000)).toFloat()
    }

    @Test fun oldPreferencesMigrateAndBackupRestoresAllControls() {
        val old = Json.decodeFromString<AppPrefsBackup>("""{"soundDetailRestoration":true}""")
        assertEquals(both, old.restoredAdaptiveSound())
        assertFalse(Json.decodeFromString<AppPrefsBackup>("{}").restoredAdaptiveSound().active)
        val custom = full.copy(intensity = 70, preserveVolume = false, reduceNoise = true, fullness = 20,
            presence = 80, detail = 70, width = 90, noiseReduction = 60)
        val backup = old.copy(soundAdaptive = custom)
        val json = Json.encodeToString(backup)
        assertFalse(json.contains("compareDry"))
        assertEquals(custom, Json.decodeFromString<AppPrefsBackup>(json).restoredAdaptiveSound())
        assertEquals(0, old.copy(soundAdaptive = custom.copy(width = -20)).restoredAdaptiveSound().width)
        assertEquals(100, custom.copy(intensity = 140).normalized().intensity)
        assertFalse(old.copy(soundAdaptive = AdaptiveSound()).restoredAdaptiveSound().active)
    }

    @Test fun noPermanentHeadroomCutWithOrWithoutEqualizer() {
        for (hz in listOf(30, 80, 300, 1000, 3400, 12000)) {
            val x = tone(hz.toDouble())
            for (mode in listOf(full, detail, both)) {
                for (eq in listOf(true, false)) {
                    val db = 20 * log10(rms(render(mode, x, eq)) / rms(x))
                    assertTrue("$hz Hz ${mode.mode} EQ=$eq changed $db dB", db in -0.75..2.6)
                }
            }
        }
    }

    @Test fun mixedSignalKeepsLevelAndOptionalBoostAddsVolume() {
        val noise = Random(53)
        val x = FloatArray(96000) { i ->
            val t = 2 * PI * i / 48000
            (0.09 * sin(83*t) + 0.062 * sin(278*t) + 0.05 * sin(900*t) + 0.044 * sin(2800*t) +
                0.023 * sin(5400*t) + 0.008 * noise.nextDouble(-1.0, 1.0)).toFloat()
        }
        for (sound in listOf(full, detail, both)) {
            val matched = render(sound, x)
            val lifted = render(sound.copy(preserveVolume = false), x)
            val change = 20 * log10(rms(matched) / rms(x))
            val boost = 20 * log10(rms(lifted) / rms(matched))
            assertTrue("${sound.mode} level $change dB", abs(change) < 0.8)
            assertTrue("${sound.mode} boost $boost dB", boost in 0.65..1.1)
            assertArrayEquals(x, render(sound.copy(intensity = 0), x), 0f)
        }
    }

    @Test fun noiseReductionFadesInForHissButLeavesQuietTonalDetailAlone() {
        val noise = Random(128)
        val hiss = FloatArray(48000) { (noise.nextFloat() - 0.5f) * 0.005f }
        val clean = detail.copy(reduceNoise = true, noiseReduction = 100)
        val quiet = tone(10000.0, 0.002)
        assertTrue(rms(render(clean, hiss)) < 0.90 * rms(render(detail, hiss)))
        assertEquals(1.0, rms(render(clean, quiet)) / rms(quiet), 0.01)
        assertTrue(render(clean, FloatArray(48000)).all { it == 0f })
    }

    @Test fun fullSoundTrebleSliderRaisesUpperBandProgressively() {
        val x = tone(1000.0, 0.18)
        val high = tone(14000.0, 0.03)
        for (i in x.indices) x[i] += high[i]
        val ratios = listOf(0, 50, 100).map {
            val y = render(full.copy(detail = it), x)
            dftAmplitudeMono(y, 14000.0) / dftAmplitudeMono(y, 1000.0)
        }
        assertTrue("Treble ratios $ratios", ratios.zipWithNext().all { (a, b) -> b > a * 1.005 })
    }

    @Test fun limiterCatchesInterSamplePeaksAndDoesNotLoseLastFrame() {
        // At a quarter sample rate, the sampled peaks are only 0.78 but
        // the continuous sine peaks at 1.10. Reconstruct the quarter-cycle peak.
        val input = FloatArray(48000) { (1.1 * sin(PI * (it + 0.5) / 2)).toFloat() }
        val output = render(detail, input, block = 997)
        val peak = rms(output) * sqrt(2.0)
        assertTrue("estimated peak=$peak", peak in 0.85..0.892)
        assertTrue(abs(output.last()) > 0.5f)
        val impulse = FloatArray(4097).also { it[4096] = 1.5f }
        val transient = render(both, impulse)
        assertTrue(transient.last() in 0.8f..0.8913f)
        assertTrue(transient.dropLast(1).all { it == 0f })
    }

    @Test fun highResolutionBuffersPreserveFormatAndDryBits() {
        for (encoding in listOf(C.ENCODING_PCM_24BIT, C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT)) {
            val fmt = AudioProcessor.AudioFormat(96000, 2, encoding)
            val buffer = ByteBuffer.allocateDirect(4096 * fmt.bytesPerFrame).order(ByteOrder.LITTLE_ENDIAN)
            repeat(4096) { i ->
                val x = (0.33 * sin(2 * PI * 3200 * i / 96000)).toFloat()
                repeat(2) {
                    when (encoding) {
                        C.ENCODING_PCM_FLOAT -> buffer.putFloat(x)
                        C.ENCODING_PCM_32BIT -> buffer.putInt((2147483648f * x).toInt() or 5)
                        else -> {
                            val v = (8388608f * x).toInt()
                            buffer.put(v.toByte()).putShort((v shr 8).toShort())
                        }
                    }
                }
            }
            buffer.flip()
            val p = SoundEnhancementProcessor()
            assertEquals(fmt, p.configure(fmt))
            p.flush(AudioProcessor.StreamMetadata.DEFAULT)
            p.queueInput(buffer.duplicate())
            assertEquals(buffer, p.output)
            p.updateSettings(SoundEnhancementSettings(enabled = true))
            p.queueInput(buffer.duplicate())
            val out = p.output.order(ByteOrder.LITTLE_ENDIAN)
            assertEquals(buffer.remaining(), out.remaining())
            assertNotEquals(buffer, out)
            out.position(3200 * fmt.bytesPerFrame)
            var peak = 0f
            while (out.hasRemaining()) {
                val x = when (encoding) {
                    C.ENCODING_PCM_FLOAT -> out.float
                    C.ENCODING_PCM_32BIT -> out.int / 2147483648f
                    else -> ((out.get().toInt() and 255) or (out.short.toInt() shl 8)) / 8388608f
                }
                peak = maxOf(peak, abs(x))
            }
            assertTrue("encoding=$encoding peak=$peak", peak in 0.46f..0.56f)
        }
    }

    @Test fun partialSinkWritesAreProcessedExactlyOnceEvenAcrossSettingChanges() {
        var first: ByteBuffer? = null
        var enabled = false
        val sink = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(AudioSink::class.java)) { _, method, args ->
            if (method.name != "handleBuffer") return@newProxyInstance null
            val data = args[0] as ByteBuffer
            if (first == null) {
                first = data
                data.position(data.position() + 16)
                false
            } else {
                assertSame(first, data)
                data.position(data.limit())
                true
            }
        } as AudioSink
        val p = SoundEnhancementProcessor(SoundEnhancementSettings(adaptive = full))
        val wrapper = EnhancementAudioSink(sink, p) { enabled = it }
        val fmt = Format.Builder().setSampleMimeType(MimeTypes.AUDIO_RAW).setSampleRate(96000)
            .setPcmEncoding(C.ENCODING_PCM_FLOAT).setChannelCount(2).build()
        wrapper.configure(AudioSink.AudioSinkConfig.Builder(fmt).build())
        assertTrue(enabled)
        val data = ByteBuffer.allocateDirect(256)
        data.position(8)
        assertFalse(wrapper.handleBuffer(data, 0L, 1))
        assertNotSame(first, data)
        assertEquals(24, data.position())
        p.updateSettings(SoundEnhancementSettings())
        assertTrue(wrapper.handleBuffer(data, 0L, 1))
        assertFalse(data.hasRemaining())
        wrapper.reset()
        assertFalse(enabled)
    }

    private fun dftAmplitudeMono(samples: FloatArray, hz: Double, start: Int = samples.size / 2, rate: Int = 48000): Double {
        var s = 0.0
        var c = 0.0
        val count = samples.size - start
        for (i in start until samples.size) {
            val angle = 2.0 * PI * hz * i / rate
            s += samples[i] * sin(angle)
            c += samples[i] * kotlin.math.cos(angle)
        }
        return 2.0 * sqrt(s * s + c * c) / count.coerceAtLeast(1)
    }

    @Test fun phaseVocoderDetailRestorationAvoidsPolyphonicIntermodulationNoise() {
        // Three carrier-band notes: true 2nd harmonics sit at 9200 & 11800 Hz,
        // while a nonlinear waveshaper would pollute 8200, 9500, 10500 Hz with sum-frequency IMD fuzz.
        val chord = FloatArray(48000) { i ->
            val t = 2.0 * PI * i / 48000.0
            (0.14 * sin(3600.0 * t) + 0.14 * sin(4600.0 * t) + 0.14 * sin(5900.0 * t)).toFloat()
        }
        for (mode in listOf(detail, both)) {
            val out = render(mode, chord)
            val h9200 = dftAmplitudeMono(out, 9200.0)
            val h11800 = dftAmplitudeMono(out, 11800.0)
            val imd8200 = dftAmplitudeMono(out, 8200.0)
            val imd9500 = dftAmplitudeMono(out, 9500.0)
            val imd10500 = dftAmplitudeMono(out, 10500.0)
            assertTrue("${mode.mode} should synthesize 9.2 kHz harmonic, got $h9200", h9200 > 0.0025)
            assertTrue("${mode.mode} should synthesize 11.8 kHz harmonic, got $h11800", h11800 > 0.0018)
            assertTrue("${mode.mode} 8.2 kHz IMD too high: $imd8200 (h9200=$h9200)", imd8200 < 0.0003)
            assertTrue("${mode.mode} 9.5 kHz IMD too high: $imd9500 (h9200=$h9200)", imd9500 < 0.0003)
            assertTrue("${mode.mode} 10.5 kHz IMD too high: $imd10500 (h11800=$h11800)", imd10500 < 0.0003)
        }
    }

    @Test fun continuousWienerNoiseReductionSuppressesHissDuringActiveMusic() {
        val rng = Random(777)
        val musicWithHiss = FloatArray(72000) { i ->
            val t = 2.0 * PI * i / 48000.0
            val music = 0.08 * sin(110.0 * t) + 0.07 * sin(440.0 * t) +
                0.06 * sin(1200.0 * t) + 0.05 * sin(2600.0 * t)
            val hiss = (rng.nextFloat() - 0.5f) * 0.008f
            (music + hiss).toFloat()
        }
        val nrCombined = both.copy(reduceNoise = true, noiseReduction = 100)
        val out = render(nrCombined, musicWithHiss)

        // Measure true high-frequency hiss energy strictly across 9–19 kHz (orthogonal to < 3 kHz music).
        fun highFreqNoiseRms(buf: FloatArray): Double {
            var power = 0.0
            var f = 9100.0
            while (f <= 19000.0) {
                val amp = dftAmplitudeMono(buf, f)
                power += amp * amp
                f += 400.0
            }
            return sqrt(power)
        }
        val dryHf = highFreqNoiseRms(musicWithHiss)
        val wetHf = highFreqNoiseRms(out)
        assertTrue(
            "Continuous Wiener NR should strongly suppress HF hiss while music plays: wet=$wetHf dry=$dryHf",
            wetHf < dryHf * 0.45,
        )
        // Core musical mid-tone at 2600 Hz must stay clear and intact.
        val dryMid = dftAmplitudeMono(musicWithHiss, 2600.0)
        val wetMid = dftAmplitudeMono(out, 2600.0)
        assertTrue("2.6 kHz musical tone altered too much: wet=$wetMid dry=$dryMid", wetMid / dryMid in 0.80..1.25)
    }

    @Test fun fullSoundWideningLeavesHighFrequencyStereoHissUntouched() {
        fun stereoSideRatioAt(freq: Double): Double {
            val p = SoundEnhancementProcessor(SoundEnhancementSettings(adaptive = full))
            val fmt = AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_FLOAT)
            p.configure(fmt)
            p.flush(AudioProcessor.StreamMetadata.DEFAULT)
            val frames = 24000
            val buf = ByteBuffer.allocateDirect(frames * 8).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until frames) {
                val t = 2.0 * PI * freq * i / 48000.0
                val m = 0.18f * sin(t).toFloat()
                val s = 0.06f * kotlin.math.cos(t).toFloat()
                buf.putFloat(m + s)
                buf.putFloat(m - s)
            }
            buf.flip()
            p.queueInput(buf)
            val out = p.output.order(ByteOrder.LITTLE_ENDIAN)
            var mid = 0.0
            var side = 0.0
            for (i in 0 until frames) {
                val l = out.float.toDouble()
                val r = out.float.toDouble()
                if (i >= frames / 2) {
                    val m = l + r
                    val s = l - r
                    mid += m * m
                    side += s * s
                }
            }
            return 3.0 * sqrt(side / mid)
        }

        val midWidth = stereoSideRatioAt(1500.0)
        val hf11k = stereoSideRatioAt(11000.0)
        val hf15k = stereoSideRatioAt(15000.0)
        assertTrue("Midrange stereo should widen cleanly, got $midWidth", midWidth > 1.15)
        assertTrue("11 kHz stereo should NOT widen hiss, got $hf11k", hf11k < 1.04)
        assertTrue("15 kHz stereo should NOT widen hiss, got $hf15k", hf15k < 1.02)
    }
}
