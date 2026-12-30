package com.sonora.music

import android.media.AudioFormat
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import com.sonora.music.core.AdaptiveSound
import com.sonora.music.core.DEFAULT_ADAPTIVE_SOUND
import com.sonora.music.core.initialAdaptiveSound
import com.sonora.music.data.requireBackupIndex
import com.sonora.music.playback.LinkedLimiter
import com.sonora.music.playback.MixerCandidate
import com.sonora.music.playback.matchesMixerPcm
import com.sonora.music.playback.selectPreferredMixerCandidate
import java.io.IOException
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ReleaseRegressionTest {
    @Test fun bitPerfectRequiresExactRateAndBypass() {
        val bp = MixerCandidate(AudioFormat.ENCODING_PCM_16BIT, 48000, true)
        val standard = MixerCandidate(AudioFormat.ENCODING_PCM_FLOAT, 96000, false)
        assertEquals(standard, selectPreferredMixerCandidate(listOf(bp, standard), 96000, true))
        assertNull(selectPreferredMixerCandidate(listOf(bp), 96000, true))
        assertNull(selectPreferredMixerCandidate(listOf(bp), 48000, false))
        assertEquals(bp, selectPreferredMixerCandidate(listOf(bp), 48000, true))
    }

    @Test fun mixerMustMatchMedia3OutputChannelsAndEncoding() {
        val pcm = AudioProcessor.AudioFormat(96000, 2, C.ENCODING_PCM_24BIT)
        assertTrue(matchesMixerPcm(pcm, AudioFormat.ENCODING_PCM_FLOAT, 2))
        assertFalse(matchesMixerPcm(pcm, AudioFormat.ENCODING_PCM_FLOAT, 1))
        assertFalse(matchesMixerPcm(pcm, AudioFormat.ENCODING_PCM_24BIT_PACKED, 2))
    }

    @Test fun onlyEmptyFreshInstallUsesNewSoundPreset() {
        assertEquals(DEFAULT_ADAPTIVE_SOUND, initialAdaptiveSound(true, 10, 10))
        assertEquals(AdaptiveSound(), initialAdaptiveSound(true, 10, 20))
        assertEquals(AdaptiveSound(), initialAdaptiveSound(false, 10, 10))
        assertEquals(AdaptiveSound(), initialAdaptiveSound(true, 0, 0))
    }

    @Test fun backupsSkipUnneededIndexAndFailPromptlyUntilRecovery() = runBlocking {
        val scanned = MutableStateFlow(false)
        val ready = MutableStateFlow(false)
        requireBackupIndex(false, scanned, ready, 0)
        suspend fun failure() = runCatching { requireBackupIndex(true, scanned, ready, 50) }.exceptionOrNull()
        assertTrue(failure() is IOException)
        scanned.value = true
        requireBackupIndex(false, scanned, ready)
        assertTrue(failure()?.message.orEmpty().contains("recovery"))
        ready.value = true
        requireBackupIndex(true, scanned, ready)
    }

    @Test fun limiterProtectsSplitStereoPulseEvenWithSingleFrameBuffers() {
        for (block in listOf(1, 2, 7, 127, 512, 1024, 2048)) {
            val limiter = LinkedLimiter(48000, 2)
            val pcm = FloatArray(4096)
            for (i in 1023..1024) {
                pcm[2 * i] = 0.87f
                pcm[2 * i + 1] = -0.435f
            }
            for (i in pcm.indices step block * 2) {
                val part = pcm.copyOfRange(i, minOf(i + block * 2, pcm.size))
                limiter.apply(part, part.size / 2)
                part.copyInto(pcm, i)
            }
            val a = pcm[2046]
            val b = pcm[2048]
            assertTrue(a > 0.4f && b > 0.2f)
            assertEquals(-a / 2, pcm[2047], 1e-6f)
            assertEquals(-b / 2, pcm[2049], 1e-6f)
            // Ideal reconstruction of two nonzero samples, independent of the limiter's FIR.
            fun sinc(x: Double) = if (x == 0.0) 1.0 else sin(PI * x) / (PI * x)
            val peak = (0..64).maxOf {
                val x = it / 64.0
                abs(a * sinc(x) + b * sinc(1 - x))
            }
            assertTrue("block=$block peak=$peak", peak < 0.93)
        }
    }
}
