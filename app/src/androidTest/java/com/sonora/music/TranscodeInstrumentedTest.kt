package com.sonora.music

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.DataReader
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.FileDataSource
import androidx.media3.decoder.DecoderInputBuffer
import androidx.media3.exoplayer.FormatHolder
import androidx.media3.exoplayer.source.SampleQueue
import androidx.media3.exoplayer.source.SampleStream
import androidx.media3.exoplayer.upstream.DefaultAllocator
import androidx.media3.extractor.DefaultExtractorInput
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.flac.FlacExtractor
import androidx.media3.extractor.wav.WavExtractor
import androidx.media3.common.util.UnstableApi as Media3UnstableApi
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sonora.music.auth.AppleAuthManager
import com.sonora.music.auth.SessionStore
import com.sonora.music.core.AudioQualityInfo
import com.sonora.music.fairplay.NativeFairPlay
import com.sonora.music.playback.ProgressiveFileRegistry
import com.sonora.music.playback.SonoraDataSourceFactory
import com.sonora.music.transcode.FlacPcmOutput
import com.sonora.music.transcode.LosslessOutputFormat
import com.sonora.music.transcode.LosslessTranscoder
import com.sonora.music.transcode.WavPcmOutput
import okhttp3.OkHttpClient
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

@RunWith(AndroidJUnit4::class)
class TranscodeInstrumentedTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context: Context get() = instrumentation.targetContext
    private val assets: Context get() = instrumentation.context

    private fun outputDir(): File {
        val base = context.getExternalFilesDir("transcode_test") ?: File(context.filesDir, "transcode_test")
        base.mkdirs()
        return base
    }

    private fun assetBytes(name: String): ByteArray =
        assets.assets.open("alac/$name").use { it.readBytes() }

    @Test
    fun flac16BitWriterRoundTrip() {
        val frames = 8000
        val pcm = sine16(frames, 44100, 440.0)
        val file = File(outputDir(), "writer16.flac")
        val writer = FlacPcmOutput(file, 44100, 2, 2)
        let {
            // Feed in uneven chunks to exercise pending-buffer logic.
            var offset = 0
            val framesPerChunk = 1000
            val chunkBytes = framesPerChunk * 2 * 2
            while (offset < pcm.size) {
                val len = minOf(chunkBytes, pcm.size - offset)
                writer.writePcm(pcm, offset, len, len / 4)
                offset += len
            }
        }
        writer.finish()

        val info = parseFlacInfo(file)
        assertEquals(44100, info.sampleRate)
        assertEquals(2, info.channels)
        assertEquals(16, info.bitsPerSample)
        assertEquals(frames.toLong(), info.totalSamples)
        assertTrue(md5(pcm).contentEquals(info.md5))

        val decoded = decodeFile(file, requestFloat = false)
        assertEquals("sample rate", 44100, decoded.sampleRate)
        assertEquals("channels", 2, decoded.channels)
        assertEquals("frames", frames, decoded.frames)
        val expected = pcm16ToFloats(pcm)
        val actual = decoded.toFloats()
        assertFloatsEqual("FLAC16 decoder output", expected, actual, tolerance = 0f)
    }

    @Test
    fun flac24BitWriterRoundTrip() {
        val frames = 4800
        val pcm = sine24(frames, 48000, 440.0)
        val file = File(outputDir(), "writer24.flac")
        val writer = FlacPcmOutput(file, 48000, 2, 3)
        writer.writePcm(pcm, 0, pcm.size, frames)
        writer.finish()

        val info = parseFlacInfo(file)
        assertEquals(48000, info.sampleRate)
        assertEquals(2, info.channels)
        assertEquals(24, info.bitsPerSample)
        assertEquals(frames.toLong(), info.totalSamples)
        assertTrue(md5(pcm).contentEquals(info.md5))

        val decoded = decodeFile(file, requestFloat = true)
        assertEquals("sample rate", 48000, decoded.sampleRate)
        assertEquals("channels", 2, decoded.channels)
        assertEquals("frames", frames, decoded.frames)
        assertTrue(
            "Expected float PCM output for 24-bit FLAC, got encoding ${decoded.pcmEncoding}",
            decoded.pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT ||
                decoded.pcmEncoding == AUDIO_ENCODING_PCM_24BIT,
        )
        val actual = decoded.toFloats()
        val expected = pcm24ToFloats(pcm)
        if (decoded.pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
            assertFloatsEqual("FLAC24 decoder output", expected, actual, tolerance = 1e-6f)
        } else {
            assertPcm24Matches(decoded.bytes, pcm)
        }
    }

    @Test
    fun wav24BitWriterRoundTrip() {
        val frames = 1000
        val pcm = sine24(frames, 48000, 1000.0)
        val file = File(outputDir(), "writer24.wav")
        val writer = WavPcmOutput(file, 48000, 2, 3)
        writer.writePcm(pcm, 0, pcm.size, frames)
        writer.finish()

        val bytes = file.readBytes()
        assertEquals(44 + pcm.size, bytes.size)
        assertEquals("RIFF", String(bytes, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(bytes, 8, 4, Charsets.US_ASCII))
        assertTrue(bytes.copyOfRange(44, bytes.size).contentEquals(pcm))
    }

    @Test
    fun plaintextMp4Transcode16BitToFlac() {
        val ref = assetBytes("ref16.raw")
        val part = writeAsset("t16.m4a")
        val outDir = File(outputDir(), "e2e16_flac").apply { deleteRecursively(); mkdirs() }
        val result = newTranscoder().transcodePlain(
            sourceQuality = AudioQualityInfo(
                codec = "ALAC",
                sampleRateHz = 44100,
                bitDepth = 16,
                channels = 2,
                isLossless = true,
            ),
            parts = listOf(part),
            outDir = outDir,
            outBaseName = "track",
            preferredOutput = LosslessOutputFormat.FLAC,
        )
        assertEquals("flac", result.file.extension)
        assertEquals(500L, result.durationMs)
        assertTrue(result.quality.transcoded)
        assertEquals("FLAC", result.quality.codec)
        assertEquals("ALAC", result.quality.sourceCodec)
        assertEquals(44100, result.quality.sampleRateHz)
        assertEquals(16, result.quality.bitDepth)
        assertTrue(result.quality.isLossless)

        val info = parseFlacInfo(result.file)
        assertEquals(44100, info.sampleRate)
        assertEquals(2, info.channels)
        assertEquals(16, info.bitsPerSample)
        assertEquals(22050L, info.totalSamples)
        assertTrue(md5(ref).contentEquals(info.md5))

        val decoded = decodeFile(result.file, requestFloat = false)
        assertEquals(22050, decoded.frames)
        assertFloatsEqual("e2e FLAC16 vs reference", pcm16ToFloats(ref), decoded.toFloats(), tolerance = 0f)
    }

    @Test
    fun streamingPlaintextMp4TranscodesIncrementally() {
        val bytes = assetBytes("t16.m4a")
        val input = object : InputStream() {
            private val delegate = ByteArrayInputStream(bytes)
            private var fed = 0

            override fun read(): Int {
                if (fed >= bytes.size) return -1
                fed++
                return delegate.read()
            }

            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (len == 0) return 0
                if (fed >= bytes.size) return -1
                val n = delegate.read(b, off, minOf(len, 512))
                if (n > 0) {
                    fed += n
                    Thread.sleep(1)
                }
                return n
            }
        }
        val outDir = File(outputDir(), "stream16_flac").apply { deleteRecursively(); mkdirs() }
        val partial = AtomicReference<com.sonora.music.transcode.TranscodedAudioResult?>()
        val result = newTranscoder().transcodeStreamingPlain(
            sourceQuality = AudioQualityInfo(
                codec = "ALAC",
                sampleRateHz = 44100,
                bitDepth = 16,
                channels = 2,
                isLossless = true,
            ),
            input = input,
            outDir = outDir,
            outBaseName = "stream",
            preferredOutput = LosslessOutputFormat.FLAC,
            expectedDurationMs = 500L,
            onPlayableReady = { partial.set(it) },
        )
        val early = partial.get()
        assertTrue("onPlayableReady was not called", early != null)
        assertTrue(
            "expected partial duration ${early?.durationMs} to be shorter than final ${result.durationMs}",
            (early?.durationMs ?: 0L) < result.durationMs,
        )
        assertEquals(result.file, early?.file)
        assertEquals("flac", result.file.extension)
        val decoded = decodeFile(result.file, requestFloat = false)
        assertEquals(22050, decoded.frames)
        assertEquals(44100, decoded.sampleRate)
    }

    @Test
    fun progressiveDataSourceReadsAppendedBytesUntilComplete() {
        val file = File(outputDir(), "growing_test.bin").apply { writeBytes("hello".toByteArray()) }
        val state = ProgressiveFileRegistry.register(file)
        val source: DataSource = SonoraDataSourceFactory(FileDataSource.Factory()).createDataSource()
        val spec = DataSpec.Builder().setUri(Uri.fromFile(file)).build()
        assertEquals(C.LENGTH_UNSET.toLong(), source.open(spec))
        val feeder = Thread {
            Thread.sleep(150)
            FileOutputStream(file, true).use { it.write(" world".toByteArray()) }
            Thread.sleep(150)
            state.markComplete()
        }
        feeder.start()
        val collected = ByteArrayOutputStream()
        val buffer = ByteArray(16)
        var timedOut = false
        val deadline = System.currentTimeMillis() + 5000L
        while (true) {
            val read = source.read(buffer, 0, buffer.size)
            if (read == C.RESULT_END_OF_INPUT) break
            if (read > 0) collected.write(buffer, 0, read)
            if (System.currentTimeMillis() > deadline) {
                timedOut = true
                break
            }
        }
        source.close()
        feeder.join(2000)
        assertTrue("progressive data source did not reach EOF", !timedOut)
        assertEquals("hello world", collected.toString("UTF-8"))
    }

    @Test
    fun growingFlacIsParseableByMedia3Extractor() {
        val bytes = assetBytes("t16.m4a")
        val input = object : InputStream() {
            private val delegate = ByteArrayInputStream(bytes)
            private var fed = 0

            override fun read(): Int {
                if (fed >= bytes.size) return -1
                fed++
                return delegate.read()
            }

            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (len == 0) return 0
                if (fed >= bytes.size) return -1
                val n = delegate.read(b, off, minOf(len, 512))
                if (n > 0) {
                    fed += n
                    Thread.sleep(1)
                }
                return n
            }
        }
        val outDir = File(outputDir(), "growing_flac_extract").apply { deleteRecursively(); mkdirs() }
        val extractorDone = CountDownLatch(1)
        val extractorOpened = CountDownLatch(1)
        val extractorError = AtomicReference<Throwable?>()
        val result = newTranscoder().transcodeStreamingPlain(
            sourceQuality = AudioQualityInfo(
                codec = "ALAC",
                sampleRateHz = 44100,
                bitDepth = 16,
                channels = 2,
                isLossless = true,
            ),
            input = input,
            outDir = outDir,
            outBaseName = "growing",
            preferredOutput = LosslessOutputFormat.FLAC,
            expectedDurationMs = 500L,
            onPlayableReady = { partial ->
                ProgressiveFileRegistry.register(partial.file)
                Thread {
                    var dataSource: DataSource? = null
                    var queue: SampleQueue? = null
                    var extractor: FlacExtractor? = null
                    try {
                        queue = SampleQueue.createWithoutDrm(DefaultAllocator(true, 64 * 1024))
                        extractor = FlacExtractor()
                        val q = queue
                        extractor.init(object : ExtractorOutput {
                            override fun track(id: Int, type: Int): TrackOutput = q
                            override fun endTracks() = Unit
                            override fun seekMap(seekMap: SeekMap) = Unit
                        })
                        extractor.seek(0, 0)
                        val ds = SonoraDataSourceFactory(FileDataSource.Factory()).createDataSource()
                        dataSource = ds
                        ds.open(DataSpec.Builder().setUri(Uri.fromFile(partial.file)).build())
                        extractorOpened.countDown()
                        val extractorInput = DefaultExtractorInput(ds, 0, C.LENGTH_UNSET.toLong())
                        val positionHolder = PositionHolder()
                        var guard = 0
                        while (guard++ < 1_000_000) {
                            val read = extractor.read(extractorInput, positionHolder)
                            if (read == Extractor.RESULT_END_OF_INPUT) break
                            if (read == Extractor.RESULT_SEEK) {
                                throw IllegalStateException("growing FLAC unexpectedly requested a seek")
                            }
                        }
                    } catch (error: Throwable) {
                        extractorError.set(error)
                    } finally {
                        runCatching { dataSource?.close() }
                        runCatching { extractor?.release() }
                        runCatching { queue?.release() }
                        extractorOpened.countDown()
                        extractorDone.countDown()
                    }
                }.start()
                assertTrue("extractor data source did not open", extractorOpened.await(5, TimeUnit.SECONDS))
            },
        )
        ProgressiveFileRegistry.markComplete(result.file)
        assertTrue("Media3 extractor did not finish reading growing FLAC", extractorDone.await(10, TimeUnit.SECONDS))
        extractorError.get()?.let { throw AssertionError("Media3 extractor failed on growing FLAC", it) }
    }

    @Test
    fun growingWavIsParseableByMedia3Extractor() {
        val bytes = assetBytes("t16.m4a")
        val input = object : InputStream() {
            private val delegate = ByteArrayInputStream(bytes)
            private var fed = 0

            override fun read(): Int {
                if (fed >= bytes.size) return -1
                fed++
                return delegate.read()
            }

            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (len == 0) return 0
                if (fed >= bytes.size) return -1
                val n = delegate.read(b, off, minOf(len, 512))
                if (n > 0) {
                    fed += n
                    Thread.sleep(1)
                }
                return n
            }
        }
        val outDir = File(outputDir(), "growing_wav_extract").apply { deleteRecursively(); mkdirs() }
        val extractorDone = CountDownLatch(1)
        val extractorOpened = CountDownLatch(1)
        val extractorError = AtomicReference<Throwable?>()
        val result = newTranscoder().transcodeStreamingPlain(
            sourceQuality = AudioQualityInfo(
                codec = "ALAC",
                sampleRateHz = 44100,
                bitDepth = 16,
                channels = 2,
                isLossless = true,
            ),
            input = input,
            outDir = outDir,
            outBaseName = "growing_wav",
            preferredOutput = LosslessOutputFormat.WAV,
            expectedDurationMs = 500L,
            onPlayableReady = { partial ->
                ProgressiveFileRegistry.register(partial.file)
                Thread {
                    var dataSource: DataSource? = null
                    var queue: SampleQueue? = null
                    var extractor: WavExtractor? = null
                    try {
                        queue = SampleQueue.createWithoutDrm(DefaultAllocator(true, 64 * 1024))
                        extractor = WavExtractor()
                        val q = queue
                        extractor.init(object : ExtractorOutput {
                            override fun track(id: Int, type: Int): TrackOutput = q
                            override fun endTracks() = Unit
                            override fun seekMap(seekMap: SeekMap) = Unit
                        })
                        extractor.seek(0, 0)
                        val ds = SonoraDataSourceFactory(FileDataSource.Factory()).createDataSource()
                        dataSource = ds
                        ds.open(DataSpec.Builder().setUri(Uri.fromFile(partial.file)).build())
                        extractorOpened.countDown()
                        val extractorInput = DefaultExtractorInput(ds, 0, C.LENGTH_UNSET.toLong())
                        val positionHolder = PositionHolder()
                        var guard = 0
                        while (guard++ < 1_000_000) {
                            val read = extractor.read(extractorInput, positionHolder)
                            if (read == Extractor.RESULT_END_OF_INPUT) break
                            if (read == Extractor.RESULT_SEEK) {
                                throw IllegalStateException("growing WAV unexpectedly requested a seek")
                            }
                        }
                    } catch (error: Throwable) {
                        extractorError.set(error)
                    } finally {
                        runCatching { dataSource?.close() }
                        runCatching { extractor?.release() }
                        runCatching { queue?.release() }
                        extractorOpened.countDown()
                        extractorDone.countDown()
                    }
                }.start()
                assertTrue("extractor data source did not open", extractorOpened.await(5, TimeUnit.SECONDS))
            },
        )
        ProgressiveFileRegistry.markComplete(result.file)
        assertEquals("wav", result.file.extension)
        assertTrue("Media3 extractor did not finish reading growing WAV", extractorDone.await(10, TimeUnit.SECONDS))
        extractorError.get()?.let { throw AssertionError("Media3 extractor failed on growing WAV", it) }
    }

    @Test
    fun plaintextMp4Transcode16BitToWav() {
        val ref = assetBytes("ref16.raw")
        val part = writeAsset("t16.m4a")
        val outDir = File(outputDir(), "e2e16_wav").apply { deleteRecursively(); mkdirs() }
        val result = newTranscoder().transcodePlain(
            sourceQuality = AudioQualityInfo(
                codec = "ALAC",
                sampleRateHz = 44100,
                bitDepth = 16,
                channels = 2,
                isLossless = true,
            ),
            parts = listOf(part),
            outDir = outDir,
            outBaseName = "track",
            preferredOutput = LosslessOutputFormat.WAV,
        )
        assertEquals("wav", result.file.extension)
        assertEquals("PCM", result.quality.codec)
        assertTrue(result.quality.transcoded)
        val bytes = result.file.readBytes()
        assertEquals(44 + ref.size, bytes.size)
        assertTrue(bytes.copyOfRange(44, bytes.size).contentEquals(ref))
    }

    @Test
    fun plaintextMp4Transcode24BitToFlac() {
        val ref = assetBytes("ref24_48.raw")
        val part = writeAsset("t24_48.m4a")
        val outDir = File(outputDir(), "e2e24_flac").apply { deleteRecursively(); mkdirs() }
        val result = newTranscoder().transcodePlain(
            sourceQuality = AudioQualityInfo(
                codec = "ALAC",
                sampleRateHz = 48000,
                bitDepth = 24,
                channels = 2,
                isLossless = true,
            ),
            parts = listOf(part),
            outDir = outDir,
            outBaseName = "track",
            preferredOutput = LosslessOutputFormat.FLAC,
        )
        assertEquals("flac", result.file.extension)
        assertEquals(250L, result.durationMs)
        assertEquals("FLAC", result.quality.codec)
        assertEquals("ALAC", result.quality.sourceCodec)
        assertEquals(24, result.quality.bitDepth)
        assertEquals(48000, result.quality.sampleRateHz)
        assertTrue(result.quality.transcoded)

        val info = parseFlacInfo(result.file)
        assertEquals(48000, info.sampleRate)
        assertEquals(2, info.channels)
        assertEquals(24, info.bitsPerSample)
        assertEquals(12000L, info.totalSamples)
        // ffmpeg drops the tail of the final partial 24-bit ALAC frame, so the reference is a prefix.
        val expectedBytes = 12000 * 2 * 3
        val decoded = decodeFile(result.file, requestFloat = true)
        assertEquals(12000, decoded.frames)
        assertTrue(
            "Expected float/24-bit PCM output, got encoding ${decoded.pcmEncoding}",
            decoded.pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT ||
                decoded.pcmEncoding == AUDIO_ENCODING_PCM_24BIT,
        )
        val refFrames = ref.size / 6
        if (decoded.pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
            val expected = pcm24ToFloats(ref) // 11712 frames
            val actual = decoded.toFloats().copyOfRange(0, expected.size)
            assertEquals(refFrames, expected.size / 2)
            assertFloatsEqual("e2e FLAC24 vs reference prefix", expected, actual, tolerance = 1e-6f)
        } else {
            val pcmPrefix = decoded.bytes.copyOfRange(0, ref.size)
            assertPcm24Matches(pcmPrefix, ref)
        }
        // Encoded decoded size sanity
        assertTrue(decoded.bytes.isNotEmpty())
        assertEquals(12000 * 2 * 3, expectedBytes)
    }

    @Test
    fun encryptedCencAlacDecryptsWithClearKey() {
        val ref = assetBytes("ref16.raw")
        val part = writeAsset("t16_cenc.m4a")
        val clearKeyUuid = java.util.UUID.fromString("1077efec-c0b2-4d02-ace3-3c1e52e2fb4b")
        val key = hex("00112233445566778899aabbccddeeff")
        val kid = hex("102030405060708090a0b0c0d0e0f001")
        val drm = android.media.MediaDrm(clearKeyUuid)
        try {
            val sessionId = drm.openSession()
            try {
                val flags = android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING or android.util.Base64.NO_WRAP
                val license = """{"keys":[{"kty":"oct","kid":"${
                    android.util.Base64.encodeToString(kid, flags)
                }","k":"${
                    android.util.Base64.encodeToString(key, flags)
                }"}],"type":"temporary"}"""
                android.util.Log.i("TranscodeTest", "clearkey license=$license")
                drm.provideKeyResponse(sessionId, license.toByteArray(Charsets.UTF_8))
                val crypto = android.media.MediaCrypto(clearKeyUuid, sessionId)
                try {
                    val outDir = File(outputDir(), "e2e_clearkey_flac").apply { deleteRecursively(); mkdirs() }
                    val result = newTranscoder().transcodePlain(
                        sourceQuality = AudioQualityInfo(
                            codec = "ALAC",
                            sampleRateHz = 44100,
                            bitDepth = 16,
                            channels = 2,
                            isLossless = true,
                        ),
                        parts = listOf(part),
                        outDir = outDir,
                        outBaseName = "encrypted",
                        preferredOutput = LosslessOutputFormat.FLAC,
                        mediaCrypto = crypto,
                    )
                    assertEquals("flac", result.file.extension)
                    assertTrue(result.quality.transcoded)
                    val info = parseFlacInfo(result.file)
                    assertEquals(22050L, info.totalSamples)
                    assertTrue("Decrypted FLAC MD5 mismatch", md5(ref).contentEquals(info.md5))
                    val decoded = decodeFile(result.file, requestFloat = false)
                    assertFloatsEqual(
                        "decrypted ClearKey FLAC vs reference",
                        pcm16ToFloats(ref),
                        decoded.toFloats(),
                        tolerance = 0f,
                    )
                } finally {
                    runCatching { crypto.release() }
                }
            } finally {
                runCatching { drm.closeSession(sessionId) }
            }
        } finally {
            drm.release()
        }
    }

    @Test
    fun widevineCdmSessionCreatesMediaCrypto() {
        val drm = com.sonora.music.playback.WidevineMediaDrm(androidx.media3.common.C.WIDEVINE_UUID)
        var sessionId: ByteArray? = null
        try {
            try {
                sessionId = drm.openSession()
            } catch (notProvisioned: android.media.NotProvisionedException) {
                android.util.Log.i("TranscodeTest", "Widevine not provisioned; requesting provisioning")
                val request = drm.getProvisionRequest()
                android.util.Log.i("TranscodeTest", "prov defaultUrl=${request.defaultUrl}")
                val provisioner = androidx.media3.exoplayer.drm.HttpMediaDrmCallback(
                    request.defaultUrl,
                    androidx.media3.datasource.DefaultHttpDataSource.Factory(),
                )
                val response = provisioner.executeProvisionRequest(
                    androidx.media3.common.C.WIDEVINE_UUID,
                    request,
                )
                android.util.Log.i("TranscodeTest", "provision response size=${response.data.size}")
                drm.provideProvisionResponse(response.data)
                sessionId = drm.openSession()
            }
            val crypto = android.media.MediaCrypto(androidx.media3.common.C.WIDEVINE_UUID, sessionId!!)
            try {
                val secure = runCatching { crypto.requiresSecureDecoderComponent(MimeTypes.AUDIO_RAW) }
                    .getOrElse { error -> -1 }
                android.util.Log.i("TranscodeTest", "widevine session opened; audio/raw requiresSecure=$secure")
            } finally {
                crypto.release()
            }
        } finally {
            sessionId?.let { runCatching { drm.closeSession(it) } }
            drm.release()
        }
    }

    @Test
    fun nativeFairPlayHelperIsExecutableAndResponds() = runBlocking {
        val native = NativeFairPlay(context)
        assertTrue("bundled native helper should be executable", native.isAvailable)
        withTimeout(20_000) { native.refresh() }
        assertTrue("helper status check should finish", !native.state.value.loading)
    }

    @Test
    fun probeDeviceTranscodeCapabilities() {
        val caps = com.sonora.music.transcode.TranscodeCapabilities.probe()
        android.util.Log.i(
            "TranscodeTest",
            "caps=$caps preferred=${caps.preferredOutput} losslessPlayable=${caps.losslessPlayable}",
        )
        val widevine = runCatching {
            android.media.MediaDrm.isCryptoSchemeSupported(androidx.media3.common.C.WIDEVINE_UUID, "video/mp4")
        }.getOrElse { -1 }
        val clearKey = runCatching {
            android.media.MediaDrm.isCryptoSchemeSupported(
                java.util.UUID.fromString("1077efec-c0b2-4d02-ace3-3c1e52e2fb4b"),
            )
        }.getOrElse { -1 }
        val rawDecoders = runCatching {
            androidx.media3.exoplayer.mediacodec.MediaCodecUtil
                .getDecoderInfos(MimeTypes.AUDIO_RAW, false, false)
                .map { it.name }
        }.getOrElse { emptyList() }
        android.util.Log.i("TranscodeTest", "widevine=$widevine clearKey=$clearKey rawDecoders=$rawDecoders")
    }

    private fun hex(value: String): ByteArray =
        ByteArray(value.length / 2) { index ->
            value.substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }

    private fun writeAsset(name: String): File {
        val file = File(outputDir(), name)
        file.writeBytes(assetBytes(name))
        return file
    }

    private fun newTranscoder(): LosslessTranscoder {
        val store = SessionStore(context)
        return LosslessTranscoder(store, AppleAuthManager(store), OkHttpClient())
    }

    private fun sine16(frames: Int, sampleRate: Int, frequency: Double): ByteArray {
        val out = ByteArray(frames * 2 * 2)
        val bb = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames) {
            val t = i.toDouble() / sampleRate
            val l = (sin(2 * PI * frequency * t) * 30000.0).roundToInt().coerceIn(-32768, 32767)
            val r = (sin(2 * PI * frequency * 1.5 * t + 0.7) * 20000.0).roundToInt().coerceIn(-32768, 32767)
            bb.putShort(l.toShort())
            bb.putShort(r.toShort())
        }
        return out
    }

    private fun sine24(frames: Int, sampleRate: Int, frequency: Double): ByteArray {
        val out = ByteArray(frames * 2 * 3)
        var at = 0
        for (i in 0 until frames) {
            val t = i.toDouble() / sampleRate
            val l = (sin(2 * PI * frequency * t) * 8_000_000.0).roundToInt().coerceIn(-8_388_608, 8_388_607)
            val r = (sin(2 * PI * frequency * 1.3 * t + 0.4) * 5_000_000.0).roundToInt().coerceIn(-8_388_608, 8_388_607)
            for (v in intArrayOf(l, r)) {
                out[at++] = (v and 0xFF).toByte()
                out[at++] = ((v shr 8) and 0xFF).toByte()
                out[at++] = ((v shr 16) and 0xFF).toByte()
            }
        }
        return out
    }

    private fun pcm16ToFloats(bytes: ByteArray): FloatArray {
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        return FloatArray(bytes.size / 2) { bb.short / 32768f }
    }

    private fun pcm24ToFloats(bytes: ByteArray): FloatArray {
        val samples = bytes.size / 3
        val out = FloatArray(samples)
        var at = 0
        for (i in 0 until samples) {
            val v = (bytes[at].toInt() and 0xFF) or
                ((bytes[at + 1].toInt() and 0xFF) shl 8) or
                (bytes[at + 2].toInt() shl 16)
            out[i] = v / 8388608f
            at += 3
        }
        return out
    }

    private fun assertPcm24Matches(actualBytes: ByteArray, expectedBytes: ByteArray) {
        // ENCODING_PCM_24BIT_PACKED is 3 bytes per sample, little-endian on Android.
        val count = minOf(actualBytes.size, expectedBytes.size) / 3
        var mismatches = 0
        for (i in 0 until count) {
            val a = (actualBytes[i * 3].toInt() and 0xFF) or
                ((actualBytes[i * 3 + 1].toInt() and 0xFF) shl 8) or
                (actualBytes[i * 3 + 2].toInt() shl 16)
            val e = (expectedBytes[i * 3].toInt() and 0xFF) or
                ((expectedBytes[i * 3 + 1].toInt() and 0xFF) shl 8) or
                (expectedBytes[i * 3 + 2].toInt() shl 16)
            if (a != e) mismatches++
        }
        assertEquals("24-bit packed mismatches over $count samples", 0, mismatches)
    }

    private fun assertFloatsEqual(label: String, expected: FloatArray, actual: FloatArray, tolerance: Float) {
        if (expected.size != actual.size) {
            fail("$label: expected ${expected.size} samples, got ${actual.size}")
        }
        var mismatches = 0
        var maxDiff = 0f
        var firstIndex = -1
        for (i in expected.indices) {
            val d = abs(expected[i] - actual[i])
            if (d > tolerance) {
                mismatches++
                if (firstIndex < 0) firstIndex = i
                if (d > maxDiff) maxDiff = d
            }
        }
        if (mismatches > 0) {
            fail(
                "$label: $mismatches mismatched samples, max diff $maxDiff, " +
                    "first at $firstIndex expected ${expected[firstIndex]} actual ${actual[firstIndex]}",
            )
        }
    }

    private data class FlacInfo(
        val sampleRate: Int,
        val channels: Int,
        val bitsPerSample: Int,
        val totalSamples: Long,
        val md5: ByteArray,
    )

    private fun parseFlacInfo(file: File): FlacInfo {
        val b = file.readBytes()
        assertTrue("File too small (${b.size})", b.size >= 42)
        assertEquals("fLaC", String(b, 0, 4, Charsets.US_ASCII))
        val sr = ((b[18].toInt() and 0xFF) shl 12) or
            ((b[19].toInt() and 0xFF) shl 4) or
            ((b[20].toInt() and 0xF0) ushr 4)
        val ch = ((b[20].toInt() and 0x0E) ushr 1) + 1
        val bits = (((b[20].toInt() and 0x01) shl 4) or ((b[21].toInt() and 0xF0) ushr 4)) + 1
        val total = ((b[21].toLong() and 0x0F) shl 32) or
            ((b[22].toLong() and 0xFF) shl 24) or
            ((b[23].toLong() and 0xFF) shl 16) or
            ((b[24].toLong() and 0xFF) shl 8) or
            (b[25].toLong() and 0xFF)
        return FlacInfo(sr, ch, bits, total, b.copyOfRange(26, 42))
    }

    private fun md5(bytes: ByteArray): ByteArray = MessageDigest.getInstance("MD5").digest(bytes)

    private data class DecodedAudio(
        val bytes: ByteArray,
        val pcmEncoding: Int,
        val sampleRate: Int,
        val channels: Int,
    ) {
        val frames: Int
            get() {
                val bytesPerSample = when (pcmEncoding) {
                    AudioFormat.ENCODING_PCM_FLOAT -> 4
                    AUDIO_ENCODING_PCM_24BIT -> 3
                    else -> 2
                }
                return bytes.size / (bytesPerSample * channels.coerceAtLeast(1))
            }

        fun toFloats(): FloatArray {
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            return when (pcmEncoding) {
                AudioFormat.ENCODING_PCM_FLOAT -> FloatArray(bytes.size / 4) { bb.float }
                AudioFormat.ENCODING_PCM_16BIT -> FloatArray(bytes.size / 2) { bb.short / 32768f }
                AUDIO_ENCODING_PCM_24BIT -> {
                    val out = FloatArray(bytes.size / 3)
                    var at = 0
                    for (i in out.indices) {
                        val v = (bytes[at].toInt() and 0xFF) or
                            ((bytes[at + 1].toInt() and 0xFF) shl 8) or
                            (bytes[at + 2].toInt() shl 16)
                        out[i] = v / 8388608f
                        at += 3
                    }
                    out
                }
                else -> throw AssertionError("Unsupported PCM encoding $pcmEncoding")
            }
        }
    }

    private companion object {
        const val AUDIO_ENCODING_PCM_24BIT = 0x7A001
    }

    private fun decodeFile(file: File, requestFloat: Boolean): DecodedAudio {
        if (file.extension.equals("flac", ignoreCase = true)) {
            return decodeFlacWithMedia3(file, requestFloat)
        }
        val extractor = MediaExtractor()
        extractor.setDataSource(file.absolutePath)
        var trackIndex = -1
        var format: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val f = extractor.getTrackFormat(i)
            val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
            if (mime.startsWith("audio/")) {
                trackIndex = i
                format = f
                break
            }
        }
        assertTrue("No audio track in ${file.name}", trackIndex >= 0)
        val fmt = format!!
        val mime = fmt.getString(MediaFormat.KEY_MIME)!!
        android.util.Log.i("TranscodeTest", "decoding ${file.name}: mime=$mime fmt=$fmt")
        if (mime == "audio/raw") {
            // Android's platform FLAC extractor presents decoded PCM as an audio/raw track.
            val bits = if (fmt.containsKey("bits-per-sample")) fmt.getInteger("bits-per-sample") else 16
            if (bits >= 24 && android.os.Build.VERSION.SDK_INT >= 31) {
                runCatching { fmt.setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_24BIT_PACKED) }
            }
            extractor.selectTrack(trackIndex)
            val enc = if (fmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) fmt.getInteger(MediaFormat.KEY_PCM_ENCODING) else -1
            val raw = ByteArrayOutputStream()
            val scratch = ByteBuffer.allocate(256 * 1024)
            while (true) {
                scratch.clear()
                val size = extractor.readSampleData(scratch, 0)
                if (size < 0) break
                scratch.position(0)
                scratch.limit(size)
                val chunk = ByteArray(size)
                scratch.get(chunk)
                raw.write(chunk)
                extractor.advance()
            }
            val sampleRate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val channels = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            runCatching { extractor.release() }
            val bytes = raw.toByteArray()
            android.util.Log.i("TranscodeTest", "raw extractor for ${file.name}: bits=$bits enc=$enc bytes=${bytes.size}")
            val encoding = when {
                enc == AudioFormat.ENCODING_PCM_FLOAT -> AudioFormat.ENCODING_PCM_FLOAT
                bits == 24 -> AUDIO_ENCODING_PCM_24BIT
                else -> AudioFormat.ENCODING_PCM_16BIT
            }
            return DecodedAudio(bytes, encoding, sampleRate, channels)
        }
        if (requestFloat && android.os.Build.VERSION.SDK_INT >= 24) {
            fmt.setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_FLOAT)
        }
        extractor.selectTrack(trackIndex)
        android.util.Log.i("TranscodeTest", "decoder mime=$mime for ${file.name}")
        val codec = MediaCodec.createDecoderByType(mime)
        android.util.Log.i("TranscodeTest", "decoder=${codec.name} for ${file.name}")
        codec.configure(fmt, null, null, 0)
        codec.start()
        val out = ByteArrayOutputStream()
        var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT
        var channels = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var sampleRate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var eosQueued = false
        var outputDone = false
        var guard = 0
        try {
            while (!outputDone && guard++ < 10_000) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val buffer = codec.getInputBuffer(inIdx)!!
                        val size = extractor.readSampleData(buffer, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 10_000)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val of = codec.outputFormat
                        android.util.Log.i("TranscodeTest", "output format for ${file.name}: $of")
                        pcmEncoding = if (of.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            of.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        } else AudioFormat.ENCODING_PCM_16BIT
                        channels = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        sampleRate = of.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    }
                    outIdx >= 0 -> {
                        val buffer = codec.getOutputBuffer(outIdx)
                        if (buffer != null && info.size > 0) {
                            buffer.position(info.offset)
                            buffer.limit(info.offset + info.size)
                            val chunk = ByteArray(info.size)
                            buffer.get(chunk)
                            out.write(chunk)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    }
                }
            }
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            runCatching { extractor.release() }
        }
        return DecodedAudio(out.toByteArray(), pcmEncoding, sampleRate, channels)
    }

    /** Decodes our FLAC output the way ExoPlayer does: Media3 FlacExtractor → platform FLAC codec. */
    @Media3UnstableApi
    private fun decodeFlacWithMedia3(file: File, requestFloat: Boolean): DecodedAudio {
        val queue = SampleQueue.createWithoutDrm(DefaultAllocator(true, 64 * 1024))
        val extractor = FlacExtractor()
        extractor.init(object : ExtractorOutput {
            override fun track(id: Int, type: Int): TrackOutput = queue
            override fun endTracks() = Unit
            override fun seekMap(seekMap: SeekMap) = Unit
        })
        extractor.seek(0, 0)
        val length = file.length()
        val dataSource = FileDataSource()
        dataSource.open(androidx.media3.datasource.DataSpec(Uri.fromFile(file)))
        var input: androidx.media3.extractor.ExtractorInput = DefaultExtractorInput(dataSource, 0, length)
        val positionHolder = PositionHolder()
        try {
            var guard = 0
            while (guard++ < 100_000) {
                val result = extractor.read(input, positionHolder)
                if (result == Extractor.RESULT_END_OF_INPUT) break
                if (result == Extractor.RESULT_SEEK) {
                    dataSource.close()
                    dataSource.open(androidx.media3.datasource.DataSpec(Uri.fromFile(file)))
                    input = DefaultExtractorInput(dataSource, positionHolder.position, length)
                }
            }
        } finally {
            runCatching { dataSource.close() }
        }

        val formatHolder = FormatHolder()
        val sampleBuffer = DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_NORMAL)
        sampleBuffer.clear()
        val formatResult = queue.read(formatHolder, sampleBuffer, SampleStream.FLAG_REQUIRE_FORMAT, false)
        assertEquals("FLAC format read", C.RESULT_FORMAT_READ, formatResult)
        val format: Format = formatHolder.format!!
        assertEquals(MimeTypes.AUDIO_FLAC, format.sampleMimeType)
        android.util.Log.i("TranscodeTest", "media3 flac format: $format")

        val mediaFormat = MediaFormat.createAudioFormat(MimeTypes.AUDIO_FLAC, format.sampleRate, format.channelCount)
        format.initializationData.firstOrNull()?.let { csd ->
            mediaFormat.setByteBuffer("csd-0", ByteBuffer.wrap(csd))
        }
        if (requestFloat) {
            mediaFormat.setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_FLOAT)
        }
        val codec = MediaCodec.createDecoderByType(MimeTypes.AUDIO_FLAC)
        codec.configure(mediaFormat, null, null, 0)
        codec.start()
        val out = ByteArrayOutputStream()
        val info = MediaCodec.BufferInfo()
        var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT
        var channels = format.channelCount
        var sampleRate = format.sampleRate
        var inputDone = false
        var eosQueued = false
        var outputDone = false
        var guard = 0
        try {
            while (!outputDone && guard++ < 20_000) {
                if (!inputDone) {
                    sampleBuffer.clear()
                    val read = queue.read(formatHolder, sampleBuffer, 0, false)
                    if (read == C.RESULT_BUFFER_READ) {
                        if (sampleBuffer.isEndOfStream) {
                            inputDone = true
                        } else {
                            sampleBuffer.flip()
                            val data = sampleBuffer.data!!
                            val size = data.remaining()
                            val frame = ByteArray(size)
                            data.get(frame)
                            var queued = false
                            var attempts = 0
                            while (!queued && attempts++ < 200) {
                                val inIdx = codec.dequeueInputBuffer(10_000)
                                if (inIdx >= 0) {
                                    val inputBuffer = codec.getInputBuffer(inIdx)!!
                                    inputBuffer.clear()
                                    assertTrue(
                                        "FLAC frame $size > input buffer ${inputBuffer.capacity()}",
                                        size <= inputBuffer.capacity(),
                                    )
                                    inputBuffer.put(frame)
                                    codec.queueInputBuffer(inIdx, 0, size, sampleBuffer.timeUs.coerceAtLeast(0L), 0)
                                    queued = true
                                } else {
                                    drainOne(codec, info, out) { pcmEncoding = it }
                                }
                            }
                            assertTrue("Could not queue FLAC frame", queued)
                        }
                    } else if (read == C.RESULT_NOTHING_READ) {
                        inputDone = true
                    }
                }
                if (inputDone && !eosQueued) {
                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        eosQueued = true
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 10_000)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val of = codec.outputFormat
                        android.util.Log.i("TranscodeTest", "media3 flac decoded output format: $of")
                        pcmEncoding = if (of.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            of.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        } else AudioFormat.ENCODING_PCM_16BIT
                        channels = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        sampleRate = of.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    }
                    outIdx >= 0 -> {
                        val outputBuffer = codec.getOutputBuffer(outIdx)
                        if (outputBuffer != null && info.size > 0 &&
                            (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                        ) {
                            outputBuffer.position(info.offset)
                            outputBuffer.limit(info.offset + info.size)
                            val chunk = ByteArray(info.size)
                            outputBuffer.get(chunk)
                            out.write(chunk)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    }
                }
            }
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            runCatching { queue.release() }
            runCatching { extractor.release() }
        }
        assertTrue("FLAC decoder did not finish", outputDone)
        return DecodedAudio(out.toByteArray(), pcmEncoding, sampleRate, channels)
    }

    private fun drainOne(
        codec: MediaCodec,
        info: MediaCodec.BufferInfo,
        out: ByteArrayOutputStream,
        onFormat: (Int) -> Unit,
    ) {
        val outIdx = codec.dequeueOutputBuffer(info, 0L)
        when {
            outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                val of = codec.outputFormat
                if (of.containsKey(MediaFormat.KEY_PCM_ENCODING)) onFormat(of.getInteger(MediaFormat.KEY_PCM_ENCODING))
            }
            outIdx >= 0 -> {
                val outputBuffer = codec.getOutputBuffer(outIdx)
                if (outputBuffer != null && info.size > 0 &&
                    (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                ) {
                    outputBuffer.position(info.offset)
                    outputBuffer.limit(info.offset + info.size)
                    val chunk = ByteArray(info.size)
                    outputBuffer.get(chunk)
                    out.write(chunk)
                }
                codec.releaseOutputBuffer(outIdx, false)
            }
        }
    }
}
