package com.sonora.music.transcode

import android.media.MediaCodec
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
import com.sonora.music.auth.AppleAuthManager
import com.sonora.music.auth.SessionStore
import kotlinx.coroutines.CancellationException
import okhttp3.OkHttpClient
import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile

/** A plain ADTS AAC file decrypted from Apple's Widevine HLS stream. */
data class DecryptedAac(
    val file: File,
    val frames: Int,
    val bytes: Long,
)

/**
 * Decrypts Apple's Widevine-encrypted AAC fMP4 HLS parts with a streaming Widevine session and
 * stores the clear AAC access units in an ADTS container.
 *
 * Apple's license endpoint refuses persistent (KEY_TYPE_OFFLINE) Widevine challenges with
 * errorCode -42585 / status -1021, while streaming challenges are issued normally. The device
 * CDM's streaming session can still decrypt each CENC sample through the framework passthrough
 * codec; writing the clear AAC frames to ADTS makes the track a normal local file with no
 * expiring offline license or network requirement.
 */
@OptIn(UnstableApi::class)
class AacAdtsDecryptor(
    private val sessionStore: SessionStore,
    private val authManager: AppleAuthManager,
    private val http: OkHttpClient,
) {
    private data class AdtsConfig(
        val sampleRate: Int,
        val channels: Int,
        val profile: Int,
        val frequencyIndex: Int,
        val channelConfig: Int,
    )

    fun decrypt(
        adamId: String,
        isLibrary: Boolean,
        parts: List<EncryptedPart>,
        outDir: File,
        outBaseName: String,
        onProgress: (Float, String) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false },
    ): DecryptedAac {
        if (parts.isEmpty()) throw IOException("No encrypted AAC parts to decrypt")
        outDir.mkdirs()
        val target = File(outDir, "$outBaseName.aac").apply {
            parentFile?.mkdirs()
            if (exists()) delete()
        }
        val writer = AdtsWriter(target)
        val totalBytes = parts.sumOf { it.file.length().coerceAtLeast(1L) }
        var processedBytes = 0L
        try {
            for ((index, part) in parts.withIndex()) {
                checkCancelled(isCancelled)
                val session = WidevineDecryptionSession.open(
                    adamId = adamId,
                    pssh = part.pssh,
                    isLibrary = isLibrary,
                    sessionStore = sessionStore,
                    authManager = authManager,
                    http = http,
                )
                var partProcessed = 0L
                try {
                    session.use {
                        partProcessed = consumePart(part.file, it.mediaCrypto, writer, isCancelled) { bytes ->
                            val fraction = ((processedBytes + bytes).toDouble() / totalBytes.coerceAtLeast(1L))
                                .coerceIn(0.0, 1.0).toFloat()
                            onProgress(fraction * 0.95f, "Decrypting audio")
                        }
                    }
                } finally {
                    processedBytes += partProcessed
                }
                Log.d(TAG, "Decrypted AAC part ${index + 1}/${parts.size}")
            }
            writer.finish()
            if (writer.frames <= 0) throw IOException("AAC stream contained no audio frames")
            onProgress(0.97f, "Finalizing offline audio")
            Log.i(TAG, "Decrypted AAC to ADTS: ${writer.frames} frames, ${writer.bytes} bytes")
            return DecryptedAac(target, writer.frames, writer.bytes)
        } catch (error: Throwable) {
            writer.closeQuietly()
            runCatching { if (target.exists() && writer.frames == 0) target.delete() }
            if (error is CancellationException) throw error
            if (error is IOException) throw error
            throw IOException(error.message ?: "AAC decryption failed", error)
        }
    }

    private fun consumePart(
        file: File,
        mediaCrypto: MediaCrypto?,
        writer: AdtsWriter,
        isCancelled: () -> Boolean,
        onProgress: (Long) -> Unit,
    ): Long {
        val reader = FileDataReader(file)
        val length = file.length()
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
        var processed = 0L

        fun ensureDecoder(format: Format) {
            if (passthrough != null) return
            val config = parseAdtsConfig(format)
            writer.configure(config)
            val decoder = PassthroughDecoder(mediaCrypto, config)
            decoder.open()
            passthrough = decoder
        }

        fun drainQueue() {
            while (true) {
                checkCancelled(isCancelled)
                buffer.clear()
                val flags = if (needFormat) SampleStream.FLAG_REQUIRE_FORMAT else 0
                val result = queue.read(formatHolder, buffer, flags, loadingFinished)
                when (result) {
                    C.RESULT_FORMAT_READ -> {
                        needFormat = false
                        formatHolder.format?.let { ensureDecoder(it) }
                    }
                    C.RESULT_BUFFER_READ -> {
                        if (buffer.isEndOfStream) {
                            partEos = true
                            break
                        }
                        if (needFormat) {
                            needFormat = false
                            formatHolder.format?.let { ensureDecoder(it) }
                        }
                        buffer.flip()
                        val data = buffer.data ?: throw IOException("AAC sample buffer has no data")
                        val size = data.remaining()
                        if (size > 0) {
                            val decoder = passthrough
                                ?: throw IOException("AAC decoder not initialized")
                            if (sampleBytes.size < size) sampleBytes = ByteArray(size)
                            data.get(sampleBytes, 0, size)
                            val crypto = if (buffer.isEncrypted) {
                                if (mediaCrypto == null) {
                                    throw IOException("Encrypted AAC sample without a Widevine session")
                                }
                                buffer.cryptoInfo.frameworkCryptoInfo
                            } else null
                            decoder.submit(
                                sampleBytes = sampleBytes,
                                sampleSize = size,
                                timeUs = buffer.timeUs.coerceAtLeast(0L),
                                cryptoInfo = crypto,
                                onFrame = { frame, frameSize -> writer.writeFrame(frame, frameSize) },
                            )
                            processed += size
                            onProgress(processed)
                        }
                    }
                    else -> break
                }
            }
        }

        try {
            var input: ExtractorInput = DefaultExtractorInput(reader, 0, length)
            while (!partEos) {
                checkCancelled(isCancelled)
                val readResult = extractor.read(input, positionHolder)
                when (readResult) {
                    Extractor.RESULT_SEEK -> {
                        val position = positionHolder.position
                        reader.seek(position)
                        input = DefaultExtractorInput(reader, position, length)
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
            runCatching { reader.close() }
        }
        return processed
    }

    private fun parseAdtsConfig(format: Format): AdtsConfig {
        val mime = format.sampleMimeType.orEmpty()
        if (mime != MimeTypes.AUDIO_AAC && !mime.contains("mp4a", ignoreCase = true)) {
            throw IOException("Expected an AAC track but found $mime")
        }
        val sampleRate = format.sampleRate
        val channels = format.channelCount
        if (sampleRate <= 0) throw IOException("AAC track has no sample rate")
        if (channels <= 0) throw IOException("AAC track has no channel count")
        val asc = format.initializationData.firstOrNull()
        var objectType = 2
        var ascFrequencyIndex: Int? = null
        var ascChannelConfig: Int? = null
        if (asc != null && asc.size >= 2) {
            objectType = (asc[0].toInt() and 0xFF) ushr 3
            if (objectType == 31 && asc.size >= 3) {
                objectType = 32 + (((asc[0].toInt() and 0x07) shl 3) or ((asc[1].toInt() and 0xFF) ushr 5))
            }
            ascFrequencyIndex = ((asc[0].toInt() and 0x07) shl 1) or ((asc[1].toInt() and 0x80) ushr 7)
            ascChannelConfig = ((asc[1].toInt() and 0x78) ushr 3)
        }
        val frequencyIndex = SAMPLE_RATES.indexOf(sampleRate).takeIf { it >= 0 }
            ?: ascFrequencyIndex?.takeIf { it in SAMPLE_RATES.indices && SAMPLE_RATES[it] == sampleRate }
            ?: throw IOException("Unsupported AAC sample rate $sampleRate Hz")
        val channelConfig = when {
            channels in 1..6 -> channels
            channels == 8 -> 7
            ascChannelConfig != null && ascChannelConfig in 1..7 -> ascChannelConfig
            else -> 2
        }
        val profile = when (objectType) {
            1, 2, 3, 4 -> objectType - 1
            // HE-AAC/PS uses the AAC-LC core profile in ADTS; SBR is discovered by the decoder.
            5, 29 -> 1
            else -> 1
        }
        return AdtsConfig(sampleRate, channels, profile, frequencyIndex, channelConfig)
    }

    private fun checkCancelled(isCancelled: () -> Boolean) {
        if (isCancelled()) throw CancellationException("AAC decryption cancelled")
    }

    private class AdtsWriter(private val target: File) : Closeable {
        private val out = BufferedOutputStream(FileOutputStream(target), 128 * 1024)
        private var config: AdtsConfig? = null
        private val header = ByteArray(7)
        var frames = 0
            private set
        var bytes = 0L
            private set
        private var finished = false

        fun configure(config: AdtsConfig) {
            val existing = this.config
            if (existing != null) return
            this.config = config
        }

        fun writeFrame(data: ByteArray, size: Int) {
            val config = config ?: throw IOException("AAC configuration missing")
            if (size <= 0) return
            val frameLength = size + 7
            if (frameLength > 0x1FFF) throw IOException("AAC frame too large for ADTS ($size bytes)")
            header[0] = 0xFF.toByte()
            header[1] = 0xF1.toByte()
            header[2] = (((config.profile shl 6) and 0xC0) or
                ((config.frequencyIndex shl 2) and 0x3C) or
                ((config.channelConfig ushr 2) and 0x01)).toByte()
            header[3] = (((config.channelConfig and 0x03) shl 6) or
                ((frameLength ushr 11) and 0x03)).toByte()
            header[4] = ((frameLength ushr 3) and 0xFF).toByte()
            header[5] = (((frameLength and 0x07) shl 5) or 0x1F).toByte()
            header[6] = 0xFC.toByte()
            out.write(header)
            out.write(data, 0, size)
            frames++
            bytes += frameLength
        }

        fun finish() {
            if (finished) return
            finished = true
            out.flush()
            out.close()
        }

        fun closeQuietly() {
            if (!finished) runCatching { out.close() }
        }

        override fun close() = finish()
    }

    @OptIn(UnstableApi::class)
    private class PassthroughDecoder(
        private val mediaCrypto: MediaCrypto?,
        private val config: AdtsConfig,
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
            }.getOrNull() ?: throw IOException("No passthrough audio decoder available")
            codec = try {
                MediaCodec.createByCodecName(codecName)
            } catch (error: Throwable) {
                throw IOException("Could not create $codecName: ${error.message}", error)
            }
            try {
                val channels = config.channels.coerceIn(1, 12)
                val format = MediaFormat.createAudioFormat(MimeTypes.AUDIO_RAW, config.sampleRate, channels).apply {
                    setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
                }
                codec.configure(format, null, mediaCrypto, 0)
                codec.start()
            } catch (error: Throwable) {
                runCatching { codec.release() }
                throw IOException(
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
            if (eos) throw IOException("Passthrough decoder already reached end of stream")
            frameHandler = onFrame
            var attempts = 0
            while (true) {
                val inputIndex = try {
                    codec.dequeueInputBuffer(TIMEOUT_US)
                } catch (error: Throwable) {
                    throw IOException("Passthrough decoder input failed: ${error.message}", error)
                }
                if (inputIndex >= 0) {
                    val buffer = codec.getInputBuffer(inputIndex)
                        ?: throw IOException("Passthrough decoder returned no input buffer")
                    buffer.clear()
                    if (sampleSize > buffer.capacity()) {
                        throw IOException("AAC packet ($sampleSize bytes) larger than passthrough input buffer (${buffer.capacity()} bytes)")
                    }
                    buffer.put(sampleBytes, 0, sampleSize)
                    try {
                        if (cryptoInfo != null) {
                            codec.queueSecureInputBuffer(inputIndex, 0, cryptoInfo, timeUs, 0)
                        } else {
                            codec.queueInputBuffer(inputIndex, 0, sampleSize, timeUs, 0)
                        }
                    } catch (error: MediaCodec.CryptoException) {
                        throw IOException("Widevine sample decryption failed (error ${error.errorCode}): ${error.message}", error)
                    } catch (error: Throwable) {
                        throw IOException("Could not queue AAC sample: ${error.message}", error)
                    }
                    queued++
                    break
                }
                drainOutputs(blocking = true, onFrame = onFrame)
                if (++attempts > 400) throw IOException("Passthrough decoder stalled while accepting samples")
            }
            drainOutputs(blocking = false, onFrame = onFrame)
        }

        private fun drainOutputs(blocking: Boolean, onFrame: (ByteArray, Int) -> Unit) {
            var emptyWaits = 0
            while (!eos) {
                val outputIndex = try {
                    codec.dequeueOutputBuffer(info, if (blocking) TIMEOUT_US else 0L)
                } catch (error: Throwable) {
                    throw IOException("Passthrough decoder output failed: ${error.message}", error)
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
            if (!eos) throw IOException("Passthrough decoder did not finish")
            if (received != queued) {
                throw IOException("Decrypted AAC sample count mismatch ($received of $queued samples)")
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

    private companion object {
        const val TAG = "SonoraTranscode"

        val SAMPLE_RATES = intArrayOf(
            96000, 88200, 64000, 48000, 44100, 32000, 24000, 22050,
            16000, 12000, 11025, 8000, 7350,
        )
    }
}
