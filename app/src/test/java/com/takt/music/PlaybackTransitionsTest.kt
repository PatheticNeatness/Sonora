package com.takt.music

import androidx.media3.common.Player
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import com.takt.music.core.AppLanguage
import com.takt.music.core.AppPrefsBackup
import com.takt.music.core.AppSettings
import com.takt.music.playback.AudioTailAnalyzer
import com.takt.music.playback.AudioTailKind
import com.takt.music.playback.ClassifiedTailWindow
import com.takt.music.playback.LiveTailSnapshot
import com.takt.music.playback.ScannedAudioTail
import com.takt.music.playback.canContinueFade
import com.takt.music.playback.classifyPcmWindow
import com.takt.music.playback.computeTailNoiseOverlay
import com.takt.music.playback.effectiveCrossfadeDurationMs
import com.takt.music.playback.equalPowerCrossfadeGains
import com.takt.music.playback.findTrailingTail
import com.takt.music.playback.shouldTriggerLiveTailCutoff
import com.takt.music.ui.stringsFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Random
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

class PlaybackTransitionsTest {

    private fun whiteNoiseSamples(count: Int, rmsDb: Double, seed: Long = 42L): FloatArray {
        val rng = Random(seed)
        val targetRms = 10.0.pow(rmsDb / 20.0)
        // Uniform [-1, 1] has RMS = 1/sqrt(3)
        val scale = targetRms * kotlin.math.sqrt(3.0)
        return FloatArray(count) { ((rng.nextDouble() * 2.0 - 1.0) * scale).toFloat() }
    }

    private fun tonalChordSamples(count: Int, sampleRate: Int, rmsDb: Double): FloatArray {
        val raw = FloatArray(count) { i ->
            val t = i.toDouble() / sampleRate
            (0.55 * sin(2.0 * PI * 261.63 * t) +
                0.30 * sin(2.0 * PI * 329.63 * t) +
                0.15 * sin(2.0 * PI * 523.25 * t)).toFloat()
        }
        var sumSq = 0.0
        for (s in raw) sumSq += s * s
        val currentRms = kotlin.math.sqrt(sumSq / count)
        val gain = (10.0.pow(rmsDb / 20.0) / currentRms).toFloat()
        for (i in raw.indices) raw[i] *= gain
        return raw
    }

    private fun toStereoPcm16(mono: FloatArray): ByteBuffer {
        val buf = ByteBuffer.allocate(mono.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (s in mono) {
            val sample = (s * 32768f).roundToInt().coerceIn(-32768, 32767).toShort()
            buf.putShort(sample)
            buf.putShort(sample)
        }
        buf.flip()
        return buf
    }

    @Test
    fun onlyPlaybackOrNaturalEndCanContinueFade() {
        assertTrue(canContinueFade(true, true, Player.STATE_READY))
        assertTrue(canContinueFade(false, true, Player.STATE_ENDED))
        assertFalse(canContinueFade(false, false, Player.STATE_READY))
        assertFalse(canContinueFade(false, true, Player.STATE_READY))
        assertFalse(canContinueFade(false, true, Player.STATE_BUFFERING))
        assertFalse(canContinueFade(false, false, Player.STATE_ENDED))
    }

    @Test
    fun oppositePolarityAndMidSongPausesDoNotSkipMusic() {
        val snapshots = mutableListOf<LiveTailSnapshot>()
        val analyzer = AudioTailAnalyzer { snapshots += it }
        analyzer.configure(AudioProcessor.AudioFormat(44100, 2, C.ENCODING_PCM_16BIT))
        analyzer.enabled = true
        val samples = FloatArray(44100 * 3) { (0.3 * sin(2 * PI * 440 * it / 44100)).toFloat() }
        val stereo = toStereoPcm16(samples)
        for (i in samples.indices) {
            val offset = i * 4 + 2
            stereo.putShort(offset, (-stereo.getShort(offset)).toShort())
        }
        analyzer.analyze(stereo)
        assertTrue(snapshots.none { it.kind != AudioTailKind.NONE })
        analyzer.analyze(toStereoPcm16(FloatArray(44100 * 5)))
        assertEquals(AudioTailKind.SILENCE, snapshots.last().kind)
        // Mid-song pause at 185s of 300s must not cut.
        assertFalse(shouldTriggerLiveTailCutoff(true, true, true, 300000, 185000, 180000, snapshots.last()))
        // Silence starting only in the final 8s (292s..297s) must be ignored.
        assertFalse(shouldTriggerLiveTailCutoff(true, true, true, 300000, 297000, 180000, snapshots.last()))
        // Long trailing silence starting 20s before end (280s..285s) triggers cutoff cleanly.
        assertTrue(shouldTriggerLiveTailCutoff(true, true, true, 300000, 285000, 180000, snapshots.last()))
    }

    @Test
    fun classifierDistinguishesSilenceWhiteNoiseAndQuietMusic() {
        val silence = FloatArray(2205) { 0f }
        assertEquals(AudioTailKind.SILENCE, classifyPcmWindow(silence, silence.size).kind)

        val faintFloor = whiteNoiseSamples(2205, rmsDb = -62.0)
        assertEquals(AudioTailKind.SILENCE, classifyPcmWindow(faintFloor, faintFloor.size).kind)

        val tapeHiss = whiteNoiseSamples(2205, rmsDb = -36.0)
        val hissMetrics = classifyPcmWindow(tapeHiss, tapeHiss.size)
        assertEquals(AudioTailKind.WHITE_NOISE, hissMetrics.kind)

        val loudStatic = whiteNoiseSamples(2205, rmsDb = -20.0)
        val staticMetrics = classifyPcmWindow(loudStatic, loudStatic.size, previousRmsDb = -20.2f)
        assertEquals(AudioTailKind.WHITE_NOISE, staticMetrics.kind)

        // Quiet solo piano / tonal fade-out at -38 dB MUST remain classified as music (NONE).
        val quietPiano = tonalChordSamples(2205, sampleRate = 44_100, rmsDb = -38.0)
        val pianoMetrics = classifyPcmWindow(quietPiano, quietPiano.size)
        assertEquals(AudioTailKind.NONE, pianoMetrics.kind)
        assertTrue(pianoMetrics.lag1Correlation > 0.85f)
    }

    @Test
    fun liveAnalyzerTracksWhiteNoiseAt44kAnd96kAndResetsOnMusic() {
        for (rate in listOf(44_100, 96_000)) {
            var latest = LiveTailSnapshot()
            val analyzer = AudioTailAnalyzer { latest = it }
            analyzer.configure(AudioProcessor.AudioFormat(rate, 2, C.ENCODING_PCM_16BIT))
            analyzer.enabled = true

            // Feed 2.6 seconds of steady white noise at -36 dB.
            val noise = whiteNoiseSamples((rate * 2.6).toInt(), rmsDb = -36.0, seed = rate.toLong())
            analyzer.analyze(toStereoPcm16(noise))
            assertEquals("rate=$rate", AudioTailKind.WHITE_NOISE, latest.kind)
            assertTrue("rate=$rate consecutive=${latest.consecutiveMs}", latest.consecutiveMs >= 2_200L)

            // Feeding 200 ms of musical signal resets tail detection cleanly.
            val music = tonalChordSamples((rate * 0.25).toInt(), sampleRate = rate, rmsDb = -16.0)
            analyzer.analyze(toStereoPcm16(music))
            assertEquals(AudioTailKind.NONE, latest.kind)
            assertEquals(0L, latest.consecutiveMs)
        }
    }

    @Test
    fun trailingTailFinderDetectsOutroAndToleratesSingleVinylPop() {
        val windows = mutableListOf<ClassifiedTailWindow>()
        var t = 140_000L
        // 10s of music (140s..150s)
        repeat(200) {
            windows += ClassifiedTailWindow(t, 50L, AudioTailKind.NONE)
            t += 50L
        }
        // 15s of white noise (150s..165s) with one 50ms vinyl click at 158s
        repeat(300) { idx ->
            val kind = if (idx == 160) AudioTailKind.NONE else AudioTailKind.WHITE_NOISE
            windows += ClassifiedTailWindow(t, 50L, kind)
            t += 50L
        }
        val tail = findTrailingTail(windows, totalDurationMs = 165_000L)
        assertNotNull(tail)
        assertEquals(150_000L, tail!!.tailStartMs)
        assertEquals(AudioTailKind.WHITE_NOISE, tail.kind)

        // Ending with music returns null.
        val endsWithMusic = windows + ClassifiedTailWindow(165_000L, 50L, AudioTailKind.NONE)
        assertNull(findTrailingTail(endsWithMusic, totalDurationMs = 165_050L))

        // Short normal ending (7.5s of silence/noise at the very end) must be ignored.
        val shortOutro = mutableListOf<ClassifiedTailWindow>()
        var st = 150_000L
        repeat(150) { shortOutro += ClassifiedTailWindow(st, 50L, AudioTailKind.NONE); st += 50L }
        repeat(150) { shortOutro += ClassifiedTailWindow(st, 50L, AudioTailKind.SILENCE); st += 50L }
        assertNull(findTrailingTail(shortOutro, totalDurationMs = 165_000L))
    }

    @Test
    fun equalPowerCrossfadePreservesConstantPowerAndClampsShortTracks() {
        val (out0, in0) = equalPowerCrossfadeGains(0f)
        assertEquals(1f, out0, 1e-4f)
        assertEquals(0f, in0, 1e-4f)

        val (out1, in1) = equalPowerCrossfadeGains(1f)
        assertEquals(0f, out1, 1e-4f)
        assertEquals(1f, in1, 1e-4f)

        for (step in 0..20) {
            val p = step / 20f
            val (o, i) = equalPowerCrossfadeGains(p)
            assertEquals(1f, o * o + i * i, 1e-3f)
        }

        assertEquals(0L, effectiveCrossfadeDurationMs(0, 180_000L))
        assertEquals(0L, effectiveCrossfadeDurationMs(8, 5_000L))
        assertEquals(5_000L, effectiveCrossfadeDurationMs(12, 15_000L))
        assertEquals(8_000L, effectiveCrossfadeDurationMs(8, 180_000L))
    }

    @Test
    fun liveCutoffAndOverlayRespectOutroZoneAndManualSeekGrace() {
        val activeNoise = LiveTailSnapshot(kind = AudioTailKind.WHITE_NOISE, consecutiveMs = 4_800L, rmsDb = -36f)
        // Too early in the song (30% through) -> must not cut.
        assertFalse(
            shouldTriggerLiveTailCutoff(
                skipEnabled = true,
                hasNext = true,
                isPlaying = true,
                durationMs = 200_000L,
                positionMs = 60_000L,
                elapsedSinceManualSeekMs = 10_000L,
                liveTail = activeNoise,
            ),
        )
        // Silence/noise starting only in the final ~8s (192.2s..197s) -> must be ignored.
        assertFalse(
            shouldTriggerLiveTailCutoff(
                skipEnabled = true,
                hasNext = true,
                isPlaying = true,
                durationMs = 200_000L,
                positionMs = 197_000L,
                elapsedSinceManualSeekMs = 10_000L,
                liveTail = activeNoise,
            ),
        )
        assertFalse(
            computeTailNoiseOverlay(
                skipEnabled = true,
                durationMs = 200_000L,
                positionMs = 197_000L,
                scannedTail = null,
                liveTail = activeNoise,
            ).hasHighlight,
        )
        // Right after manual seek into a long tail -> grace period blocks immediate cut.
        assertFalse(
            shouldTriggerLiveTailCutoff(
                skipEnabled = true,
                hasNext = true,
                isPlaying = true,
                durationMs = 200_000L,
                positionMs = 186_000L,
                elapsedSinceManualSeekMs = 500L,
                liveTail = activeNoise,
            ),
        )
        // In outro (tail started at 181.2s, ~18.8s left), sustained white noise, past seek grace -> triggers cutoff.
        assertTrue(
            shouldTriggerLiveTailCutoff(
                skipEnabled = true,
                hasNext = true,
                isPlaying = true,
                durationMs = 200_000L,
                positionMs = 186_000L,
                elapsedSinceManualSeekMs = 5_000L,
                liveTail = activeNoise,
            ),
        )

        // Pre-scanned tail in the final 7s is also ignored by overlay.
        val shortScan = ScannedAudioTail(tailStartMs = 193_000L, durationMs = 200_000L, kind = AudioTailKind.SILENCE)
        assertFalse(
            computeTailNoiseOverlay(
                skipEnabled = true,
                durationMs = 200_000L,
                positionMs = 195_000L,
                scannedTail = shortScan,
                liveTail = LiveTailSnapshot(),
            ).hasHighlight,
        )

        val scan = ScannedAudioTail(tailStartMs = 160_000L, durationMs = 200_000L, kind = AudioTailKind.WHITE_NOISE)
        val overlayBeforeTail = computeTailNoiseOverlay(
            skipEnabled = true,
            durationMs = 200_000L,
            positionMs = 100_000L,
            scannedTail = scan,
            liveTail = LiveTailSnapshot(),
        )
        assertTrue(overlayBeforeTail.hasHighlight)
        assertEquals(0.8f, overlayBeforeTail.startFraction!!, 1e-4f)
        assertFalse(overlayBeforeTail.activeNow)

        val overlayInsideTail = computeTailNoiseOverlay(
            skipEnabled = true,
            durationMs = 200_000L,
            positionMs = 165_000L,
            scannedTail = scan,
            liveTail = LiveTailSnapshot(),
        )
        assertTrue(overlayInsideTail.activeNow)
        assertEquals(AudioTailKind.WHITE_NOISE, overlayInsideTail.kind)

        // Disabled setting clears overlay cleanly.
        assertFalse(
            computeTailNoiseOverlay(
                skipEnabled = false,
                durationMs = 200_000L,
                positionMs = 165_000L,
                scannedTail = scan,
                liveTail = activeNoise,
            ).hasHighlight,
        )
    }

    @Test
    fun transitionPrefsDefaultsAndLocalizationCoverAllLanguages() {
        assertFalse(AppSettings().skipTrailingSilenceAndNoise)
        assertEquals(0, AppSettings().crossfadeSeconds)
        assertFalse(AppPrefsBackup().skipTrailingSilenceAndNoise)
        assertEquals(0, AppPrefsBackup().crossfadeSeconds)

        for (lang in listOf(AppLanguage.ENGLISH, AppLanguage.RUSSIAN, AppLanguage.FRENCH, AppLanguage.KOREAN)) {
            val s = stringsFor(lang)
            assertTrue(s.playbackTransitionsSectionTitle.isNotBlank())
            assertTrue(s.skipTrailingNoiseTitle.isNotBlank())
            assertTrue(s.crossfadeTitle.isNotBlank())
            assertTrue(s.crossfadeDurationLabel(0).isNotBlank())
            assertTrue(s.crossfadeDurationLabel(6).contains("6"))
            assertTrue(s.progressCrossfading("Next Song").contains("Next Song"))
            assertTrue(s.progressWhiteNoiseTail.isNotBlank())
        }
    }
}
