package com.sonora.music

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.exoplayer.audio.AudioSink
import com.sonora.music.core.*
import com.sonora.music.playback.*
import com.sonora.music.ui.description
import com.sonora.music.ui.label
import java.lang.reflect.Proxy
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*
import kotlin.random.Random
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class AuroraTest {
    private val defaults = AuroraTuning()
    private val flat = defaults.copy(intensity = 0, noise = 0)
    private fun settings(t: AuroraTuning) = SoundEnhancementSettings(aurora = AuroraSettings(true, t))

    private fun render(
        samples: FloatArray,
        tuning: AuroraTuning = defaults,
        rate: Int = 48000,
        channels: Int = 1,
        block: Int = 997,
        volume: Float = 1f,
        config: SoundEnhancementSettings = settings(tuning),
        change: (Int, SoundEnhancementProcessor) -> Unit = { _, _ -> },
    ): FloatArray {
        val processor = SoundEnhancementProcessor(config)
        processor.mediaVolume = volume
        processor.configure(AudioProcessor.AudioFormat(rate, channels, C.ENCODING_PCM_FLOAT))
        processor.flush(AudioProcessor.StreamMetadata.DEFAULT)
        val out = FloatArray(samples.size)
        var written = 0
        fun collect() {
            val result = processor.output.order(ByteOrder.LITTLE_ENDIAN)
            while (result.hasRemaining()) out[written++] = result.float
        }
        val input = ByteBuffer.allocateDirect(block * channels * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (start in samples.indices step block * channels) {
            change(start, processor)
            input.clear()
            for (i in start until min(start + block * channels, samples.size)) input.putFloat(samples[i])
            input.flip()
            processor.queueInput(input)
            assertFalse(input.hasRemaining())
            collect()
        }
        processor.queueEndOfStream()
        collect()
        assertTrue(processor.isEnded)
        assertEquals(samples.size, written)
        return out
    }

    private fun wave(hz: Int, i: Int, rate: Int = 48000) = sin(2 * PI * hz * i / rate).toFloat()

    private fun amplitude(x: FloatArray, hz: Int, rate: Int = 48000): Double {
        var c = 0.0
        var s = 0.0
        for (i in x.size / 2 until x.size) {
            val w = 2 * PI * hz * i / rate
            c += cos(w) * x[i]
            s += sin(w) * x[i]
        }
        return hypot(c, s) * 4 / x.size
    }

    private fun rms(x: FloatArray): Double =
        sqrt((x.size / 2 until x.size).sumOf { x[it].toDouble().pow(2) } * 2 / x.size)

    @Test fun v2IsOptInAndBothVersionsSurviveProfileAndSettingsRoundTrips() {
        val old = AuroraSettings.decode("""{"enabled":true,"tuning":{"bass":17}}""")
        assertFalse(old.tuning.isV2)
        val v2 = old.switchVersion()
        assertEquals(AuroraStyle.ADAPTIVE, v2.tuning.style)
        val custom = v2.withTuning(v2.tuning.copy(style = AuroraStyle.CUSTOM, crossfeed = 34, virtualBass = 10))
            .saveProfile("Custom")
        val restored = AuroraSettings.decode(custom.encode())
        assertEquals(custom, restored)
        assertEquals(old.tuning, restored.switchVersion().tuning)
        assertEquals(custom, restored.switchVersion().switchVersion())
        assertEquals(custom, restored.switchVersion().withTuning(restored.profiles.single().tuning))
    }

    @Test fun outputCorrectionAppliesOnlyToActiveV2AndLeavesTheSavedTuningIntact() {
        val route = AuroraOutput(8, "Headset", HeadphoneSignature.BRIGHT)
        val classic = SoundEnhancementSettings()
        assertSame(classic, classic.forOutput(route))
        val legacy = settings(defaults)
        assertSame(legacy, legacy.forOutput(route))
        val current = settings(defaults.preset(AuroraStyle.STUDIO))
        assertEquals(HeadphoneSignature.BRIGHT, current.forOutput(route).forPlayback().aurora.tuning.headphones)
        assertEquals(HeadphoneSignature.NEUTRAL, current.forOutput(null).aurora.tuning.headphones)
        val disabled = current.selectAurora(false)
        assertSame(disabled, disabled.forOutput(route))
    }

    @Test fun v2StylesAreChunkIndependentAndKeepStereoMonoCompatible() {
        val x = FloatArray(33600) { 0.6f * wave(400, it / 2) + 0.5f * wave(6000, it / 2) }
        for (style in AuroraStyle.entries.drop(1)) {
            val t = defaults.preset(style).copy(crossfeed = 70, virtualBass = 45)
            val a = render(x, t, channels = 2)
            val b = render(x, t, channels = 2, block = 37)
            assertArrayEquals(a, b, 0f)
            for (i in a.indices step 2) {
                assertTrue(abs(a[i]) <= 1f)
                assertEquals(a[i], a[i + 1], 0f)
            }
        }
        for (rate in listOf(8000, 16000, 44100, 96000, 192000, 384000)) {
            val t = defaults.preset(AuroraStyle.RESTORE)
            val y = render(FloatArray(16000) { wave(510, it, rate) }, t, rate)
            assertTrue(y.all { it.isFinite() && abs(it) <= 1f })
        }
    }

    @Test fun v2VirtualBassAddsAnOctaveAndCrossfeedReducesHardPanning() {
        val t = flat.copy(style = AuroraStyle.CUSTOM)
        val sub = FloatArray(48000) { 0.2f * wave(60, it) }
        assertTrue(amplitude(render(sub, t), 120) < 0.0001)
        assertTrue(amplitude(render(sub, t.copy(virtualBass = 100)), 120) > 0.02)
        val left = FloatArray(48000) { if (it % 2 == 0) 0.3f * wave(500, it / 2) else 0f }
        val mixed = render(left, t.copy(crossfeed = 100), channels = 2)
        assertTrue(abs(mixed[40001]) > 0.01f)
        assertTrue(render(FloatArray(20000), t.copy(virtualBass = 100)).all { it == 0f })
    }

    @Test fun v2MeasuresAfterEqAndReportsRealInputPeaks() {
        val t = flat.copy(graphic = listOf(0, 0, 0, 0, 0, 4, 0, 0, 0, 0), autoPreamp = false)
        val x = FloatArray(96000) { 0.1f * wave(1000, it) }
        var reading: AuroraReading? = null
        val y = render(x, t.copy(style = AuroraStyle.CUSTOM)) { _, p -> reading = p.auroraReading }
        assertTrue(rms(y) < rms(render(x, t)) * 0.8)
        val r = checkNotNull(reading)
        assertEquals(-20f, r.peakDb, 0.15f)
        assertEquals(3f, r.crestDb, 0.6f)
        assertTrue(r.gainDb < -2f)
        assertEquals(0f, r.limiterDb, 0.01f)
        assertTrue(r.cutoffHz in 900..1900)
    }

    @Test fun v2RelievesCongestionAndAddsHarmonicsOnlyWhereNeeded() {
        val t = defaults.preset(AuroraStyle.RESTORE).copy(intensity = 100)
        val mix = FloatArray(96000) { 0.2f * wave(630, it) + 0.08f * wave(2100, it) }
        fun ratio(y: FloatArray) = amplitude(y, 2100) / amplitude(y, 630)
        assertTrue(ratio(render(mix, t.copy(separation = 100))) > 1.15 * ratio(render(mix, t.copy(separation = 0))))
        val dull = FloatArray(96000) { 0.14f * wave(4600, it) + 0.08f * wave(5900, it) }
        assertTrue(amplitude(render(dull, t), 9200) > 0.001)
        val bright = FloatArray(dull.size) { dull[it] + 0.04f * wave(9200, it) }
        assertEquals(amplitude(render(bright, t.copy(detail = 0)), 9200), amplitude(render(bright, t), 9200), 0.0003)
    }

    @Test fun v2ControlsTameSharpTrebleAndPreserveTonalDetail() {
        val t = defaults.preset(AuroraStyle.STUDIO).copy(intensity = 100, noise = 0, detail = 0)
        val x = FloatArray(48000) { 0.15f * wave(6700, it) + 0.06f * wave(1100, it) }
        fun ratio(y: FloatArray) = amplitude(y, 6700) / amplitude(y, 1100)
        assertTrue(ratio(render(x, t.copy(deEss = 100))) < ratio(render(x, t.copy(deEss = 0))) * 0.85)
        val quiet = flat.copy(style = AuroraStyle.CUSTOM, noise = 100)
        val tone = FloatArray(48000) { wave(9600, it) * 0.002f }
        assertEquals(1.0, rms(render(tone, quiet)) / rms(tone), 0.015)
        val random = Random(31)
        val hiss = FloatArray(96000) { (random.nextFloat() - 0.5f) * 0.04f }
        assertTrue(rms(render(hiss, quiet)) < 0.92 * rms(hiss))
    }

    @Test fun classicAndAuroraAreMutuallyExclusiveIncludingRestoredProfiles() {
        val classic = SoundEnhancementSettings(enabled = true, preset = SoundEnhancementPreset.BASS_BOOST,
            adaptive = AdaptiveSound(mode = EnhancementMode.COMBINED, intensity = 100))
        val both = classic.copy(aurora = AuroraSettings(true).saveProfile("Headphones"))
        assertFalse(both.eqActive)
        val classicTab = both.copy(compareDry = true).selectAurora(false)
        assertFalse(classicTab.compareDry)
        assertTrue(classicTab.eqActive)
        assertEquals(both, classicTab.selectAurora(true))
        assertEquals(settings(defaults), both.forPlayback())
        val x = FloatArray(24000) { 0.1f * wave(80, it) + 0.08f * wave(4000, it) }
        assertArrayEquals(render(x), render(x, config = both), 0f)
        assertArrayEquals(render(x, config = classic), render(x, config = both.copy(aurora = both.aurora.copy(enabled = false))), 0f)
        assertFalse(Json.decodeFromString<AppPrefsBackup>("{}").aurora.enabled)
        val backup = AppPrefsBackup(aurora = both.aurora)
        assertEquals(backup, Json.decodeFromString<AppPrefsBackup>(Json.encodeToString(backup)))
        assertEquals(both.aurora, AuroraSettings.decode(both.aurora.encode()))
        assertFalse(AuroraSettings.decode("broken").enabled)
        val bad = AuroraTuning(graphic = listOf(100), bands = listOf(AuroraBand(-2, -60, 0))).normalized()
        assertEquals(10, bad.graphic.size)
        assertEquals(9, bad.graphic.first())
        assertEquals(4, bad.bands.size)
        assertEquals(AuroraBand(30, -9, 3), bad.bands.first())
    }

    @Test fun switchingTabsLeavesOnlyTheSelectedEngineAfterTheFade() {
        val classic = SoundEnhancementSettings(
            enabled = true, preset = SoundEnhancementPreset.BASS_BOOST,
            adaptive = AdaptiveSound(mode = EnhancementMode.COMBINED),
        )
        val aurora = classic.selectAurora(true)
        val block = 1024
        val section = block * 12
        val x = FloatArray(3 * section) { 0.06f * wave(80, it) + 0.03f * wave(4600, it) }
        val switched = render(x, config = classic, block = block) { offset, processor ->
            if (offset == section) processor.updateSettings(aurora)
            if (offset == 2 * section) processor.updateSettings(aurora.selectAurora(false))
        }
        // Each incoming engine starts from fresh PCM. After the 30 ms transition its
        // samples must be identical to rendering the same section alone.
        for ((start, isolated) in listOf(section to settings(defaults), 2 * section to classic)) {
            val reference = render(x.copyOfRange(start, start + section), config = isolated, block = block)
            assertArrayEquals(reference.copyOfRange(1440, section),
                switched.copyOfRange(start + 1440, start + section), 0f)
        }
    }

    @Test fun lookAheadIsChunkInvariantAndIncludesFirstAndLastSamples() {
        val x = FloatArray(4096)
        x[0] = 0.1f
        x[1023] = 0.87f
        x[1024] = 0.87f
        x[x.lastIndex] = -1.5f
        val out = render(x, flat, block = x.size)
        for (block in listOf(1, 7, 127, 1024)) assertArrayEquals(out, render(x, flat, block = block), 0f)
        assertEquals(x[0], out[0], 1e-6f)
        assertTrue(out.last() in -0.886f..-0.84f)
        assertEquals(out[1023], out[1024], 1e-5f)
        assertTrue((out[1023] + out[1024]) * 2 / PI < 0.91)
        assertArrayEquals(floatArrayOf(0.25f), render(floatArrayOf(0.25f), flat), 0f)
    }

    @Test fun switchingAndDryComparisonKeepTheTimelineAndFlushDiscardsOldAudio() {
        val x = FloatArray(49000) { 0.14f * wave(1000, it) }
        val y = render(x, flat, block = 127) { i, p ->
            if (i % 2540 == 0) p.updateSettings(when (i / 2540 % 3) {
                0 -> SoundEnhancementSettings()
                1 -> settings(flat)
                else -> settings(flat).copy(compareDry = true)
            })
        }
        assertArrayEquals(x, y, 1e-5f)
        val p = SoundEnhancementProcessor(settings(defaults))
        p.configure(AudioProcessor.AudioFormat(48000, 1, C.ENCODING_PCM_FLOAT))
        p.flush(AudioProcessor.StreamMetadata.DEFAULT)
        p.queueInput(ByteBuffer.allocateDirect(4).order(ByteOrder.LITTLE_ENDIAN).putFloat(1f).apply { flip() })
        assertEquals(1, p.bufferedFrames)
        p.flush(AudioProcessor.StreamMetadata.DEFAULT)
        p.queueEndOfStream()
        assertEquals(0, p.output.remaining())
    }

    @Test fun originalComparisonDoesNotUseHeadphoneEq() {
        val x = FloatArray(16000) { 0.1f * wave(1000, it) }
        val boosted = settings(defaults.copy(graphic = List(10) { 6 }))
        assertArrayEquals(x, render(x, config = boosted.copy(compareDry = true)), 0f)
    }

    @Test fun sinkRetriesTailAndAdjustsTimestampsWithoutDuplicatingSamples() {
        var writes = 0
        var drains = 0
        var bytes = 0
        var partial: ByteBuffer? = null
        val sink = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(AudioSink::class.java)) { _, method, args ->
            when (method.name) {
                "playToEndOfStream" -> { drains++; null }
                "handleBuffer" -> {
                    val data = args[0] as ByteBuffer
                    val time = args[1] as Long
                    writes++
                    if (writes == 1) assertEquals(0L, time) else assertEquals(802L * 1000000 / 48000, time)
                    if (writes == 2) {
                        partial = data
                        bytes += 4
                        data.position(4)
                        false
                    } else {
                        if (writes == 3) assertSame(partial, data)
                        bytes += data.remaining()
                        data.position(data.limit())
                        true
                    }
                }
                else -> null
            }
        } as AudioSink
        val wrapper = EnhancementAudioSink(sink, SoundEnhancementProcessor(settings(flat))) {}
        val fmt = Format.Builder().setSampleMimeType(MimeTypes.AUDIO_RAW).setSampleRate(48000)
            .setPcmEncoding(C.ENCODING_PCM_16BIT).setChannelCount(2).build()
        wrapper.configure(AudioSink.AudioSinkConfig.Builder(fmt).build())
        assertTrue(wrapper.handleBuffer(ByteBuffer.allocateDirect(96 * 4), 0L, 1))
        assertTrue(wrapper.handleBuffer(ByteBuffer.allocateDirect(904 * 4), 2000L, 1))
        wrapper.playToEndOfStream()
        assertEquals(0, drains)
        wrapper.playToEndOfStream()
        assertEquals(1, drains)
        assertEquals(4000, bytes)
        assertEquals(3, writes)
    }

    @Test fun graphicAndParametricMeasurementsMatchGraphAndPreamp() {
        for (rate in listOf(48000, 96000, 192000)) {
            val x = FloatArray(rate / 2) { 0.1f * wave(1000, it, rate) }
            for (parametric in listOf(false, true)) {
                val eq = flat.copy(parametric = parametric, graphic = List(10) { if (it == 5) 6 else 0 },
                    bands = listOf(AuroraBand(1000, 6, 25)) + flat.bands.drop(1), autoPreamp = false)
                val response = AuroraResponse(eq, rate)
                val measured = 20 * log10(rms(render(x, eq, rate)) / rms(x))
                assertEquals(6.0, measured, 0.05)
                assertEquals(response.db(1000.0), measured, 0.05)
                assertEquals(1.0, rms(render(x, eq.copy(autoPreamp = true), rate)) / rms(x), 0.01)
            }
        }
    }

    @Test fun cleanupAttenuatesStationaryHissWithoutErasingQuietTones() {
        val random = Random(31)
        val hiss = FloatArray(48000) { (random.nextFloat() - 0.5f) * 0.02f }
        val tone = FloatArray(48000) { wave(9600, it) * 0.002f }
        val clean = flat.copy(noise = 100)
        val ratio = rms(render(hiss, clean)) / rms(hiss)
        assertTrue("hiss ratio $ratio", ratio < 0.9)
        assertEquals(1.0, rms(render(tone, clean)) / rms(tone), 0.015)
        assertTrue(render(FloatArray(8000)).all { it == 0f })
    }

    @Test fun harmonicsRespectExistingTrebleAndDoNotMixCarriers() {
        val x = FloatArray(48000) { 0.14f * wave(4600, it) + 0.08f * wave(5900, it) }
        val restored = render(x)
        assertTrue(amplitude(restored, 9200) > 0.001)
        assertTrue(amplitude(restored, 11800) > 0.0005)
        assertTrue(amplitude(restored, 10500) < 0.0002)
        val bright = FloatArray(x.size) { x[it] + 0.04f * wave(9200, it) }
        val delta = amplitude(render(bright), 9200) - amplitude(render(bright, defaults.copy(detail = 0)), 9200)
        assertTrue("added $delta", abs(delta) < 0.0003)
    }

    @Test fun listeningLevelAndHeadphoneCorrectionAdjustBassSelectively() {
        val x = FloatArray(48000) { 0.09f * wave(64, it) + 0.15f * wave(1000, it) }
        fun ratio(y: FloatArray) = amplitude(y, 64) / amplitude(y, 1000)
        val normal = ratio(render(x))
        val low = ratio(render(x, volume = 0.1f))
        assertTrue("bass ratio $low vs $normal", low > normal * 1.04)
        assertTrue(ratio(render(x, defaults.copy(headphones = HeadphoneSignature.BASS_HEAVY))) < normal * 0.8)
    }

    @Test fun stressExtremeSettingsAtAllRatesAndCheckStereoBalance() {
        val hot = AuroraTuning(intensity = 100, presence = 100, detail = 100, width = 100,
            transients = 100, bass = 100, noise = 100, graphic = List(10) { 9 }, autoPreamp = false)
        for (rate in listOf(8000, 22050, 32000, 44100, 48000, 88200, 96000, 192000, 384000)) {
            val x = FloatArray(rate / 2 * 2) { 0.88f * wave(200, it / 2, rate) + 0.18f * wave(3100, it / 2, rate) }
            val y = render(x, hot, rate, 2)
            assertTrue("$rate", y.all { it.isFinite() && abs(it) <= 0.89f })
            for (i in y.indices step 2) assertEquals(y[i], y[i + 1], 0.0001f)
        }
        val stereo = render(FloatArray(4096) { 0.1f }, flat.copy(balance = 100), channels = 2)
        assertEquals(0f, stereo[1000], 0f)
        assertEquals(0.1f, stereo[1001], 0f)
    }

    @Test fun stereoWidthTargetsMidrangeAndPreservesMonoFoldDown() {
        val x = FloatArray(96000) {
            val i = it / 2
            val side = 0.045f * wave(1250, i) + 0.03f * wave(55, i)
            0.18f * wave(700, i) + if (it % 2 == 0) side else -side
        }
        val wide = render(x, defaults.copy(width = 100), channels = 2)
        val narrow = render(x, defaults.copy(width = 0), channels = 2)
        fun side(y: FloatArray) = FloatArray(48000) { y[2 * it] - y[2 * it + 1] }
        fun mid(y: FloatArray) = FloatArray(48000) { y[2 * it] + y[2 * it + 1] }
        val midRatio = amplitude(mid(wide), 700) / amplitude(mid(narrow), 700)
        val bassRatio = amplitude(side(wide), 55) / amplitude(side(narrow), 55)
        val widthRatio = amplitude(side(wide), 1250) / amplitude(side(narrow), 1250)
        assertTrue("width $widthRatio", widthRatio > 1.15)
        assertEquals(1.0, midRatio, 0.06)
        assertEquals(midRatio, bassRatio, 0.02)
    }

    @Test fun attackControlEmphasizesOnsetsMoreThanSustainedLevels() {
        val x = FloatArray(48000) { if (it < 8000) 0f else 0.18f * wave(1600, it) }
        val attack = render(x, defaults.copy(transients = 100))
        val soft = render(x, defaults.copy(transients = 0))
        fun peak(y: FloatArray) = (8000..8440).maxOf { abs(y[it]) }
        assertTrue(peak(attack) > 1.1 * peak(soft))
        assertEquals(1.0, rms(attack) / rms(soft), 0.01)
    }

    @Test fun packedIntegerAudioKeepsPrecisionAndLengthIncludingEos() {
        for (enc in listOf(C.ENCODING_PCM_16BIT, C.ENCODING_PCM_24BIT, C.ENCODING_PCM_32BIT)) {
            val p = SoundEnhancementProcessor(settings(flat))
            val fmt = AudioProcessor.AudioFormat(96000, 2, enc)
            assertEquals(fmt, p.configure(fmt))
            p.flush(AudioProcessor.StreamMetadata.DEFAULT)
            val src = ByteBuffer.allocateDirect(1023 * fmt.bytesPerFrame).order(ByteOrder.LITTLE_ENDIAN)
            repeat(1023) { i ->
                for (n in listOf(12345 + i, -12345 - i)) {
                    when (enc) {
                        C.ENCODING_PCM_16BIT -> src.putShort(n.toShort())
                        C.ENCODING_PCM_24BIT -> src.put(n.toByte()).putShort((n shr 8).toShort())
                        else -> src.putInt(n shl 8)
                    }
                }
            }
            src.flip()
            p.queueInput(src.duplicate())
            val result = ByteBuffer.allocate(src.remaining()).put(p.output)
            p.queueEndOfStream()
            result.put(p.output)
            result.flip()
            assertEquals("encoding $enc", src, result)
        }
    }

    @Test fun dynamicEqOpensCongestedMidsAndLoudnessControlIsOptional() {
        val x = FloatArray(96000) { 0.16f * wave(295, it) + 0.12f * wave(1950, it) }
        fun separation(y: FloatArray) = amplitude(y, 1950) / amplitude(y, 295)
        val open = render(x)
        val neutral = render(x, defaults.copy(presence = 0))
        assertTrue(separation(open) > separation(neutral) * 1.1)
        val louder = render(x, defaults.copy(preserveVolume = false))
        assertTrue(rms(louder) / rms(open) in 1.07..1.15)
    }

    @Test fun auroraSummaryAndNonFiniteSafetyAndClampedTimestamps() {
        val en = com.sonora.music.ui.stringsFor(AppLanguage.ENGLISH)
        assertEquals("Aurora · 55%", com.sonora.music.ui.auroraActiveSummary(defaults, en))
        assertEquals(
            "Aurora · EQ",
            com.sonora.music.ui.auroraActiveSummary(
                flat.copy(headphones = HeadphoneSignature.BRIGHT),
                en,
            ),
        )
        assertEquals(
            "Aurora · Noise 40%",
            com.sonora.music.ui.auroraActiveSummary(flat.copy(noise = 40), en),
        )
        assertEquals("Aurora · 0%", com.sonora.music.ui.auroraActiveSummary(flat, en))
        assertEquals(
            "Aurora 2.0 · Adaptive",
            com.sonora.music.ui.auroraActiveSummary(defaults.preset(AuroraStyle.ADAPTIVE), en),
        )
        for (lang in listOf(AppLanguage.ENGLISH, AppLanguage.RUSSIAN, AppLanguage.FRENCH, AppLanguage.KOREAN)) {
            val strings = com.sonora.music.ui.stringsFor(lang)
            for (style in AuroraStyle.entries) {
                assertTrue(style.label(strings).isNotBlank())
                assertTrue(style.description(strings).isNotBlank())
            }
        }
        assertFalse(flat.hasAnyEffect)
        assertTrue(flat.copy(balance = 10).hasEqOrCorrection)

        // Verify non-finite PCM samples cannot crash integer encoders.
        val p = SoundEnhancementProcessor(settings(flat))
        val fmt = AudioProcessor.AudioFormat(48000, 1, C.ENCODING_PCM_FLOAT)
        p.configure(fmt)
        p.flush(AudioProcessor.StreamMetadata.DEFAULT)
        val bad = ByteBuffer.allocateDirect(8).order(ByteOrder.LITTLE_ENDIAN)
            .putFloat(Float.NaN).putFloat(Float.POSITIVE_INFINITY).apply { flip() }
        p.queueInput(bad)
        p.queueEndOfStream()
        val out = p.output.order(ByteOrder.LITTLE_ENDIAN)
        while (out.hasRemaining()) assertTrue(out.float.isFinite())

        // Verify EnhancementAudioSink never emits a negative timestamp when look-ahead exceeds early pts.
        val observedPts = mutableListOf<Long>()
        val sink = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(AudioSink::class.java)) { _, method, args ->
            when (method.name) {
                "handleBuffer" -> {
                    observedPts += args[1] as Long
                    (args[0] as ByteBuffer).apply { position(limit()) }
                    true
                }
                else -> null
            }
        } as AudioSink
        val wrapper = EnhancementAudioSink(sink, SoundEnhancementProcessor(settings(flat))) {}
        val fmt16 = Format.Builder().setSampleMimeType(MimeTypes.AUDIO_RAW).setSampleRate(48000)
            .setPcmEncoding(C.ENCODING_PCM_16BIT).setChannelCount(2).build()
        wrapper.configure(AudioSink.AudioSinkConfig.Builder(fmt16).build())
        assertTrue(wrapper.handleBuffer(ByteBuffer.allocateDirect(96 * 4), 0L, 1))
        assertTrue(wrapper.handleBuffer(ByteBuffer.allocateDirect(904 * 4), 500L, 1))
        assertTrue(observedPts.isNotEmpty())
        assertTrue(observedPts.all { it >= 0L })
    }
}
