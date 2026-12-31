package com.takt.music.transcode

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCrypto
import android.media.MediaFormat
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.DataReader
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.DecoderInputBuffer
import androidx.media3.exoplayer.FormatHolder
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.exoplayer.source.SampleQueue
import androidx.media3.exoplayer.source.SampleStream
import androidx.media3.exoplayer.upstream.DefaultAllocator
import androidx.media3.extractor.DefaultExtractorInput
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.mp4.FragmentedMp4Extractor
import androidx.media3.extractor.text.SubtitleParser
import com.takt.music.auth.AppleAuthManager
import com.takt.music.auth.SessionStore
import com.takt.music.core.AudioQualityInfo
import kotlinx.coroutines.CancellationException
import okhttp3.OkHttpClient
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer

/** One encrypted HLS part (patched init segment + concatenated media segments) and its Widevine PSSH. */
data class EncryptedPart(val file: File, val pssh: String)

data class TranscodedAudioResult(
    val file: File,
    val quality: AudioQualityInfo,
    val durationMs: Long,
)

class LosslessTranscodeException(message: String, cause: Throwable? = null) : IOException(message, cause)

/**
 * Downloads aside, this is the on-device lossless pipeline:
 *
 *  1. Media3's [FragmentedMp4Extractor] + [SampleQueue] parse the local fMP4 (init already has the
 *     per-part KID patched into its `tenc` boxes) and hand over samples with their CENC `senc`
 *     metadata (`CryptoInfo` with IV, subsample map and cbcs pattern).
 *  2. The framework passthrough codec (`c2.android.raw.decoder`) is configured with the Widevine
 *     [MediaCrypto] session and `queueSecureInputBuffer` decrypts each sample without decoding it.
 *     This is the only way an app can obtain clear samples from platform Widevine (L3) on Android.
 *  3. The pure-Kotlin [AlacDecoder] decodes each clear ALAC frame to PCM.
 *  4. PCM is written to FLAC via the platform FLAC encoder (or WAV PCM when needed).
 */
@OptIn(UnstableApi::class)
class LosslessTranscoder(
    private val sessionStore: SessionStore,
    private val authManager: AppleAuthManager,
    private val http: OkHttpClient,
) {
    fun transcode(
        adamId: String,
        isLibrary: Boolean,
        sourceQuality: AudioQualityInfo,
        parts: List<EncryptedPart>,
        outDir: File,
        outBaseName: String,
        preferredOutput: LosslessOutputFormat? = TranscodeCapabilities.current().preferredOutput,
        onProgress: (Float, String) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false },
    ): TranscodedAudioResult {
        if (parts.isEmpty()) throw LosslessTranscodeException("No encrypted audio parts to transcode")
        return runEngine(
            sourceQuality = sourceQuality,
            outDir = outDir,
            outBaseName = outBaseName,
            preferredOutput = preferredOutput,
            onProgress = onProgress,
            isCancelled = isCancelled,
            partCount = parts.size,
            partTotalBytes = parts.sumOf { it.file.length().coerceAtLeast(1L) },
            processPart = { index, engine ->
                val part = parts[index]
                val session = WidevineDecryptionSession.open(
                    adamId = adamId,
                    pssh = part.pssh,
                    isLibrary = isLibrary,
                    sessionStore = sessionStore,
                    authManager = authManager,
                    http = http,
                )
                session.use {
                    engine.consumePart(part.file, session.mediaCrypto)
                }
            },
        )
    }

    /** Plaintext (or explicitly keyed) variant of the pipeline for instrumented tests. */
    internal fun transcodePlain(
        sourceQuality: AudioQualityInfo,
        parts: List<File>,
        outDir: File,
        outBaseName: String,
        preferredOutput: LosslessOutputFormat? = TranscodeCapabilities.current().preferredOutput,
        mediaCrypto: MediaCrypto? = null,
        onProgress: (Float, String) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false },
    ): TranscodedAudioResult {
        if (parts.isEmpty()) throw LosslessTranscodeException("No audio parts to transcode")
        return runEngine(
            sourceQuality = sourceQuality,
            outDir = outDir,
            outBaseName = outBaseName,
            preferredOutput = preferredOutput,
            onProgress = onProgress,
            isCancelled = isCancelled,
            partCount = parts.size,
            partTotalBytes = parts.sumOf { it.length().coerceAtLeast(1L) },
            processPart = { index, engine ->
                engine.consumePart(parts[index], mediaCrypto = mediaCrypto)
            },
        )
    }

    /** Streaming variant used for progressive native FairPlay playback. */
    internal fun transcodeStreamingPlain(
        sourceQuality: AudioQualityInfo,
        input: InputStream,
        outDir: File,
        outBaseName: String,
        preferredOutput: LosslessOutputFormat? = TranscodeCapabilities.current().preferredOutput,
        expectedDurationMs: Long = 0L,
        onProgress: (Float, String) -> Unit = { _, _ -> },
        onPlayableReady: (TranscodedAudioResult) -> Unit = {},
        isCancelled: () -> Boolean = { false },
    ): TranscodedAudioResult {
        return runEngine(
            sourceQuality = sourceQuality,
            outDir = outDir,
            outBaseName = outBaseName,
            preferredOutput = preferredOutput,
            onProgress = onProgress,
            isCancelled = isCancelled,
            partCount = 1,
            partTotalBytes = 0L,
            expectedDurationMs = expectedDurationMs,
            onPlayableReady = onPlayableReady,
            processPart = { _, engine ->
                engine.consumeStream(input, mediaCrypto = null)
            },
        )
    }

    private fun runEngine(
        sourceQuality: AudioQualityInfo,
        outDir: File,
        outBaseName: String,
        preferredOutput: LosslessOutputFormat?,
        onProgress: (Float, String) -> Unit,
        isCancelled: () -> Boolean,
        partCount: Int,
        partTotalBytes: Long,
        expectedDurationMs: Long = 0L,
        onPlayableReady: ((TranscodedAudioResult) -> Unit)? = null,
        processPart: (Int, EngineSession) -> Unit,
    ): TranscodedAudioResult {
        if (preferredOutput == null) {
            throw LosslessTranscodeException("No lossless output format is supported on this device")
        }
        val engine = EngineSession(
            outDir = outDir,
            outBaseName = outBaseName,
            requestedOutput = preferredOutput,
            onProgress = onProgress,
            isCancelled = isCancelled,
            partCount = partCount,
            partTotalBytes = partTotalBytes,
            sourceQuality = sourceQuality,
            expectedDurationMs = expectedDurationMs,
            onPlayableReady = onPlayableReady,
        )
        try {
            engine.open()
            for (index in 0 until partCount) {
                engine.checkCancelled()
                processPart(index, engine)
            }
            engine.finish(sourceQuality)
            return engine.result(sourceQuality)
        } catch (error: Throwable) {
            engine.closeQuietly()
            if (error is CancellationException) throw error
            if (error is LosslessTranscodeException) throw error
            throw LosslessTranscodeException(error.message ?: error.javaClass.simpleName, error)
        }
    }

    private inner class EngineSession(
        private val outDir: File,
        private val outBaseName: String,
        private val requestedOutput: LosslessOutputFormat,
        private val onProgress: (Float, String) -> Unit,
        private val isCancelled: () -> Boolean,
        private val partCount: Int,
        private val partTotalBytes: Long,
        private val sourceQuality: AudioQualityInfo,
        private val expectedDurationMs: Long = 0L,
        private val onPlayableReady: ((TranscodedAudioResult) -> Unit)? = null,
    ) {
        private var alacConfig: AlacConfig? = null
        private var alacDecoder: AlacDecoder? = null
        private var pcmBuffer: ByteBuffer? = null
        private var pcmOutput: PcmOutput? = null
        private var outputFormat: LosslessOutputFormat? = null
        private var outFile: File? = null
        private var totalFrames = 0L
        private var processedBytes = 0L
        private var lastProgressAt = 0L
        private var currentPart = 0
        private var finished = false
        private var playableReadyReported = false

        fun open() {
            outDir.mkdirs()
        }

        fun checkCancelled() {
            if (isCancelled()) throw CancellationException("Lossless transcoding cancelled")
        }

        private fun ensureOutput(format: Format) {
            if (alacConfig != null) {
                // A second part re-parses the same ALAC config; refuse inconsistent streams.
                val existing = alacConfig!!
                val cookie = format.initializationData.firstOrNull()
                    ?: throw LosslessTranscodeException("ALAC track is missing its magic cookie")
                val next = try {
                    AlacConfig.parse(cookie)
                } catch (error: Throwable) {
                    throw LosslessTranscodeException("Invalid ALAC config: ${error.message}", error)
                }
                if (next.bitDepth != existing.bitDepth || next.channels != existing.channels ||
                    next.sampleRate != existing.sampleRate || next.frameLength != existing.frameLength
                ) {
                    throw LosslessTranscodeException("ALAC stream parameters changed between HLS parts")
                }
                return
            }
            val mime = format.sampleMimeType.orEmpty()
            if (mime != MimeTypes.AUDIO_ALAC) {
                throw LosslessTranscodeException("Expected an ALAC track but found $mime")
            }
            val cookie = format.initializationData.firstOrNull()
                ?: throw LosslessTranscodeException("ALAC track is missing its magic cookie")
            val config = try {
                AlacConfig.parse(cookie)
            } catch (error: Throwable) {
                throw LosslessTranscodeException("Invalid ALAC config: ${error.message}", error)
            }
            if (config.outputBytes >= 4) {
                // Android's FLAC encoder tops out at 24-bit; 32-bit ALAC goes to WAV.
                if (requestedOutput == LosslessOutputFormat.FLAC) {
                    Log.w(TAG, "32-bit ALAC source: using WAV output instead of FLAC")
                }
            }
            val chosen = if (config.outputBytes >= 4) LosslessOutputFormat.WAV else requestedOutput
            val target = File(outDir, "$outBaseName.${chosen.extension}").apply {
                parentFile?.mkdirs()
                if (exists()) delete()
            }
            val output = try {
                pcmOutputFor(chosen, target, config.sampleRate, config.outputChannels, config.outputBytes)
            } catch (error: Throwable) {
                throw LosslessTranscodeException("Could not create ${chosen.label} output: ${error.message}", error)
            }
            alacConfig = config
            alacDecoder = AlacDecoder(config)
            pcmBuffer = ByteBuffer.allocate(config.frameLength * config.outputChannels * config.outputBytes)
            pcmOutput = output
            outputFormat = chosen
            outFile = target
            Log.i(
                TAG,
                "Transcoding ALAC ${config.sampleRate} Hz/${config.bitDepth}-bit/${config.channels}ch to ${chosen.label}",
            )
        }

        fun consumePart(file: File, mediaCrypto: MediaCrypto?) {
            currentPart++
            val reader = FileDataReader(file)
            try {
                consumeSource(reader, file.length(), mediaCrypto, seekable = true)
            } finally {
                runCatching { reader.close() }
            }
            Log.d(TAG, "Finished HLS part $currentPart/$partCount (${processedBytes} bytes processed)")
        }

        fun consumeStream(input: InputStream, mediaCrypto: MediaCrypto?) {
            currentPart++
            val reader = InputStreamDataReader(input)
            try {
                consumeSource(reader, Long.MAX_VALUE, mediaCrypto, seekable = false)
            } finally {
                runCatching { reader.close() }
            }
            Log.d(TAG, "Finished streamed part $currentPart/$partCount (${processedBytes} bytes processed)")
        }

        private fun consumeSource(
            dataReader: DataReader,
            length: Long,
            mediaCrypto: MediaCrypto?,
            seekable: Boolean,
        ) {
            val queue = SampleQueue.createWithoutDrm(DefaultAllocator(true, 64 * 1024))
            val extractor = FragmentedMp4Extractor(SubtitleParser.Factory.UNSUPPORTED)
            extractor.init(object : ExtractorOutput {
                override fun track(id: Int, type: Int): TrackOutput = queue
                override fun endTracks() = Unit
                override fun seekMap(seekMap: SeekMap) = Unit
            })
            extractor.seek(0, 0)
            val positionHolder = PositionHolder()
            val formatHolder = FormatHolder()
            val buffer = DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_NORMAL)
            var needFormat = true
            var loadingFinished = false
            var partEos = false
            var sampleBytes = ByteArray(0)
            var passthrough: PassthroughDecoder? = null

            fun ensureDecoder() {
                val config = alacConfig ?: throw LosslessTranscodeException("No ALAC format seen")
                if (passthrough == null) {
                    val decoder = PassthroughDecoder(mediaCrypto, config)
                    decoder.open()
                    passthrough = decoder
                }
            }

            fun drainQueue() {
                while (true) {
                    checkCancelled()
                    buffer.clear()
                    val flags = if (needFormat) SampleStream.FLAG_REQUIRE_FORMAT else 0
                    val result = queue.read(formatHolder, buffer, flags, loadingFinished)
                    when (result) {
                        C.RESULT_FORMAT_READ -> {
                            needFormat = false
                            formatHolder.format?.let { ensureOutput(it) }
                        }
                        C.RESULT_BUFFER_READ -> {
                            try {
                                if (buffer.isEndOfStream) {
                                    partEos = true
                                    break
                                }
                                if (needFormat) {
                                    needFormat = false
                                    formatHolder.format?.let { ensureOutput(it) }
                                }
                                ensureDecoder()
                                buffer.flip()
                                val data = buffer.data ?: throw LosslessTranscodeException("Sample buffer has no data")
                                val size = data.remaining()
                                if (size > 0) {
                                    if (sampleBytes.size < size) sampleBytes = ByteArray(size)
                                    data.get(sampleBytes, 0, size)
                                    val crypto = if (buffer.isEncrypted) {
                                        if (mediaCrypto == null) {
                                            throw LosslessTranscodeException("Encrypted ALAC sample without a Widevine session")
                                        }
                                        buffer.cryptoInfo.frameworkCryptoInfo
                                    } else null
                                    val decoder = passthrough!!
                                    decoder.submit(
                                        sampleBytes = sampleBytes,
                                        sampleSize = size,
                                        timeUs = buffer.timeUs.coerceAtLeast(0L),
                                        cryptoInfo = crypto,
                                        onFrame = ::handleDecryptedFrame,
                                    )
                                    processedBytes += size
                                    maybeReportProgress()
                                }
                            } finally {
                                // Return consumed 64 KiB allocator blocks to SampleQueue immediately.
                                // Otherwise the queue retains the entire compressed track until release().
                                queue.discardToRead()
                            }
                        }
                        else -> {
                            queue.discardToRead()
                            break
                        }
                    }
                }
            }

            try {
                var input: ExtractorInput = DefaultExtractorInput(dataReader, 0, length)
                while (!partEos) {
                    checkCancelled()
                    val readResult = extractor.read(input, positionHolder)
                    when (readResult) {
                        Extractor.RESULT_SEEK -> {
                            val position = positionHolder.position
                            val fileReader = dataReader as? FileDataReader
                            if (!seekable || fileReader == null) {
                                throw LosslessTranscodeException("Streaming ALAC input requested an unsupported seek")
                            }
                            fileReader.seek(position)
                            input = DefaultExtractorInput(dataReader, position, length)
                        }
                        Extractor.RESULT_END_OF_INPUT -> {
                            loadingFinished = true
                            drainQueue()
                            break
                        }
                        else -> Unit
                    }
                    drainQueue()
                    if (!loadingFinished && input.position >= length) {
                        loadingFinished = true
                        drainQueue()
                    }
                }
                if (!partEos) {
                    loadingFinished = true
                    drainQueue()
                }
                passthrough?.finish()
            } finally {
                runCatching { passthrough?.close() }
                runCatching { queue.release() }
                runCatching { extractor.release() }
            }
        }
        private fun handleDecryptedFrame(frame: ByteArray, size: Int) {
            val decoder = alacDecoder ?: throw LosslessTranscodeException("ALAC decoder not initialized")
            val output = pcmOutput ?: throw LosslessTranscodeException("PCM output not initialized")
            val pcm = pcmBuffer!!
            pcm.clear()
            val frames = try {
                decoder.decode(frame, 0, size, pcm)
            } catch (error: Throwable) {
                throw LosslessTranscodeException(
                    "ALAC decode failed after $totalFrames frames: ${error.message ?: error.javaClass.simpleName}",
                    error,
                )
            }
            if (frames <= 0) return
            output.writePcm(pcm.array(), 0, pcm.position(), frames)
            totalFrames += frames
            val config = alacConfig
            if (!playableReadyReported && onPlayableReady != null && config != null) {
                val expectedFrames = if (expectedDurationMs > 0L) {
                    expectedDurationMs * config.sampleRate / 1000L
                } else 0L
                val targetFrames = if (expectedFrames > 0L) {
                    minOf(config.sampleRate.toLong() * 2L, expectedFrames / 4L)
                } else {
                    config.sampleRate.toLong() * 2L
                }
                val readyFrames = maxOf(config.frameLength * 4L, targetFrames)
                if (totalFrames >= readyFrames && output.finalLength > 256L) {
                    playableReadyReported = true
                    onPlayableReady(buildResult(config, output, outputFormat!!, outFile!!))
                }
            }
        }

        private fun maybeReportProgress() {
            val now = System.nanoTime()
            val config = alacConfig
            val durationFraction = if (expectedDurationMs > 0L && config != null) {
                val decodedMs = totalFrames * 1000.0 / config.sampleRate
                (decodedMs / expectedDurationMs.toDouble()).toFloat()
            } else {
                null
            }
            if (now - lastProgressAt < 120_000_000L && (durationFraction ?: 0f) < 1f) return
            lastProgressAt = now
            val fraction = (durationFraction ?: (processedBytes.toDouble() / partTotalBytes.coerceAtLeast(1L)).toFloat())
                .coerceIn(0f, 1f)
            val format = outputFormat?.label ?: "FLAC"
            onProgress(fraction * 0.95f, "Transcoding ALAC → $format")
        }

        fun finish(sourceQuality: AudioQualityInfo) {
            if (finished) return
            finished = true
            val output = pcmOutput ?: throw LosslessTranscodeException("HLS stream contained no playable ALAC track")
            output.finish()
            if (totalFrames <= 0L) throw LosslessTranscodeException("ALAC stream decoded no audio")
            onProgress(0.97f, "Finalizing ${outputFormat?.label ?: "audio"} file")
        }

        fun result(sourceQuality: AudioQualityInfo): TranscodedAudioResult {
            val config = alacConfig ?: throw LosslessTranscodeException("No ALAC config")
            val output = pcmOutput ?: throw LosslessTranscodeException("No output file")
            val format = outputFormat ?: throw LosslessTranscodeException("No output format")
            val target = outFile ?: throw LosslessTranscodeException("No output path")
            val result = buildResult(config, output, format, target)
            Log.i(
                TAG,
                "Transcoded ${result.durationMs} ms to ${format.label} (${output.finalLength} bytes, ~${result.quality.bitrateKbps} kbps)",
            )
            return result
        }

        private fun buildResult(
            alacConfig: AlacConfig,
            output: PcmOutput,
            format: LosslessOutputFormat,
            target: File,
        ): TranscodedAudioResult {
            val durationMs = totalFrames * 1000L / alacConfig.sampleRate
            val outBitDepth = when (format) {
                LosslessOutputFormat.FLAC -> if (alacConfig.outputBytes == 2) 16 else 24
                LosslessOutputFormat.WAV -> alacConfig.outputBytes * 8
            }
            val bitrateKbps = if (durationMs > 0) {
                ((output.finalLength * 8L) / durationMs).toInt().coerceAtLeast(0)
            } else 0
            val quality = sourceQuality.copy(
                codec = if (format == LosslessOutputFormat.FLAC) "FLAC" else "PCM",
                bitrateKbps = bitrateKbps,
                sampleRateHz = alacConfig.sampleRate,
                bitDepth = outBitDepth,
                channels = alacConfig.outputChannels,
                isLossless = true,
                isHiRes = alacConfig.sampleRate > 48_000,
                group = sourceQuality.group,
                transcoded = true,
                sourceCodec = sourceQuality.codec.ifBlank { "ALAC" },
                sourceBitDepth = sourceQuality.bitDepth.takeIf { it > 0 } ?: alacConfig.bitDepth,
                sourceSampleRateHz = sourceQuality.sampleRateHz.takeIf { it > 0 } ?: alacConfig.sampleRate,
                sourceBitrateKbps = sourceQuality.bitrateKbps,
            )
            return TranscodedAudioResult(target, quality, durationMs)
        }

        fun closeQuietly() {
            runCatching { pcmOutput?.close() }
            val file = outFile
            if (file != null && file.exists() && !finished) {
                runCatching { file.delete() }
            }
        }
    }

    /**
     * Framework passthrough codec configured with [mediaCrypto]. `queueSecureInputBuffer` decrypts
     * each CENC sample; the clear bytes are returned in the output buffer untouched, because
     * `c2.android.raw.decoder` passes its input straight through.
     */
    @OptIn(UnstableApi::class)
    private class PassthroughDecoder(
        private val mediaCrypto: MediaCrypto?,
        private val config: AlacConfig,
    ) : Closeable {
        private val codec: MediaCodec
        private val info = MediaCodec.BufferInfo()
        private var frameBuffer = ByteArray(0)
        private var queued = 0
        private var received = 0
        private var eos = false
        private var closed = false
        private var frameHandler: ((ByteArray, Int) -> Unit)? = null

        init {
            val codecName = runCatching {
                MediaCodecUtil.getDecryptOnlyDecoderInfo()?.name
            }.getOrNull() ?: throw LosslessTranscodeException("No passthrough audio decoder available")
            codec = try {
                MediaCodec.createByCodecName(codecName)
            } catch (error: Throwable) {
                throw LosslessTranscodeException("Could not create $codecName: ${error.message}", error)
            }
            try {
                val channels = config.outputChannels.coerceIn(1, 12)
                val maxInputBytes = maxOf(64 * 1024, config.frameLength * config.channels * 4 + 4096)
                val format = MediaFormat.createAudioFormat(MimeTypes.AUDIO_RAW, config.sampleRate, channels).apply {
                    setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, maxInputBytes)
                }
                codec.configure(format, null, mediaCrypto, 0)
                codec.start()
            } catch (error: Throwable) {
                runCatching { codec.release() }
                throw LosslessTranscodeException(
                    "Could not configure passthrough decoder ($codecName): ${error.message ?: error.javaClass.simpleName}",
                    error,
                )
            }
        }

        fun open() = Unit

        fun submit(
            sampleBytes: ByteArray,
            sampleSize: Int,
            timeUs: Long,
            cryptoInfo: MediaCodec.CryptoInfo?,
            onFrame: (ByteArray, Int) -> Unit,
        ) {
            if (eos) throw LosslessTranscodeException("Passthrough decoder already reached end of stream")
            frameHandler = onFrame
            var attempts = 0
            while (true) {
                val inputIndex = try {
                    codec.dequeueInputBuffer(TIMEOUT_US)
                } catch (error: Throwable) {
                    throw LosslessTranscodeException("Passthrough decoder input failed: ${error.message}", error)
                }
                if (inputIndex >= 0) {
                    val buffer = codec.getInputBuffer(inputIndex)
                        ?: throw LosslessTranscodeException("Passthrough decoder returned no input buffer")
                    buffer.clear()
                    if (sampleSize > buffer.capacity()) {
                        throw LosslessTranscodeException(
                            "ALAC packet ($sampleSize bytes) larger than passthrough input buffer (${buffer.capacity()} bytes)",
                        )
                    }
                    buffer.put(sampleBytes, 0, sampleSize)
                    try {
                        if (cryptoInfo != null) {
                            codec.queueSecureInputBuffer(inputIndex, 0, cryptoInfo, timeUs, 0)
                        } else {
                            codec.queueInputBuffer(inputIndex, 0, sampleSize, timeUs, 0)
                        }
                    } catch (error: MediaCodec.CryptoException) {
                        throw LosslessTranscodeException(
                            "Widevine sample decryption failed (error ${error.errorCode}): ${error.message}",
                            error,
                        )
                    } catch (error: Throwable) {
                        throw LosslessTranscodeException("Could not queue sample: ${error.message}", error)
                    }
                    queued++
                    break
                }
                drainOutputs(blocking = true, onFrame = onFrame)
                if (++attempts > 400) {
                    throw LosslessTranscodeException("Passthrough decoder stalled while accepting samples")
                }
            }
            drainOutputs(blocking = false, onFrame = onFrame)
        }

        private fun drainOutputs(blocking: Boolean, onFrame: (ByteArray, Int) -> Unit) {
            var emptyWaits = 0
            while (!eos) {
                val outputIndex = try {
                    codec.dequeueOutputBuffer(info, if (blocking) TIMEOUT_US else 0L)
                } catch (error: Throwable) {
                    throw LosslessTranscodeException("Passthrough decoder output failed: ${error.message}", error)
                }
                when {
                    outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (!blocking || ++emptyWaits >= 60) return
                    }
                    outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> Unit
                    outputIndex >= 0 -> {
                        emptyWaits = 0
                        val outputBuffer = codec.getOutputBuffer(outputIndex)
                        val flags = info.flags
                        try {
                            if (outputBuffer != null && info.size > 0 &&
                                (flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                            ) {
                                if (frameBuffer.size < info.size) frameBuffer = ByteArray(info.size)
                                outputBuffer.position(info.offset)
                                outputBuffer.limit(info.offset + info.size)
                                outputBuffer.get(frameBuffer, 0, info.size)
                                received++
                                onFrame(frameBuffer, info.size)
                            }
                        } finally {
                            runCatching { codec.releaseOutputBuffer(outputIndex, false) }
                        }
                        if (flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            eos = true
                            return
                        }
                    }
                }
            }
        }

        fun finish() {
            if (closed) return
            val consumer = frameHandler ?: { _, _ -> }
            var queuedEos = false
            var attempts = 0
            while (!eos && attempts < 400) {
                if (!queuedEos) {
                    val idx = codec.dequeueInputBuffer(TIMEOUT_US)
                    if (idx >= 0) {
                        codec.queueInputBuffer(idx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        queuedEos = true
                    }
                }
                drainOutputs(blocking = true, onFrame = consumer)
                attempts++
            }
            if (!eos) throw LosslessTranscodeException("Passthrough decoder did not finish")
            if (received != queued) {
                throw LosslessTranscodeException("Decrypted sample count mismatch ($received of $queued samples)")
            }
        }

        override fun close() {
            if (closed) return
            closed = true
            runCatching { codec.stop() }
            runCatching { codec.release() }
        }

        private companion object {
            const val TIMEOUT_US = 10_000L
        }
    }

    private class FileDataReader(file: File) : DataReader, Closeable {
        private val raf = RandomAccessFile(file, "r")

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (length == 0) return 0
            val read = raf.read(buffer, offset, length)
            return if (read == -1) C.RESULT_END_OF_INPUT else read
        }

        fun seek(position: Long) {
            raf.seek(position)
        }

        override fun close() {
            raf.close()
        }
    }

    private class InputStreamDataReader(private val input: InputStream) : DataReader, Closeable {
        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (length == 0) return 0
            val read = input.read(buffer, offset, length)
            return if (read == -1) C.RESULT_END_OF_INPUT else read
        }

        override fun close() {
            input.close()
        }
    }

    private companion object {
        const val TAG = "TaktTranscode"
    }
}
