package com.sonora.music.transcode

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import androidx.annotation.OptIn
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

/**
 * Sink for decoded interleaved little-endian PCM produced by [AlacDecoder]. Implementations write
 * the final playable container (FLAC or WAV) incrementally so a long hi-res track never sits in
 * memory.
 */
interface PcmOutput : Closeable {
    val file: File

    /** [frames] samples per channel, [length] bytes of interleaved PCM starting at [offset]. */
    fun writePcm(data: ByteArray, offset: Int, length: Int, frames: Int)

    /** Finalizes headers; must be called exactly once after the last [writePcm]. */
    fun finish()

    /** Total file length in bytes after [finish]. */
    val finalLength: Long
}

/** 32-bit PCM WAV writer used as fallback when a FLAC encoder/decoder is unavailable (or for 32-bit ALAC). */
class WavPcmOutput(
    target: File,
    private val sampleRate: Int,
    private val channels: Int,
    private val bytesPerSample: Int,
) : PcmOutput {
    override val file: File = target
    private val out = FileOutputStream(target)
    private val bytesPerFrame = channels * bytesPerSample
    private var dataBytes = 0L
    private var finished = false

    init {
        if (bytesPerSample !in 1..4) throw IOException("Unsupported WAV sample width $bytesPerSample")
        // Start as a streaming WAV (unknown/max sizes) so a growing file can be read before finish().
        writeHeader(dataSize = 0xFFFFFFFFL)
    }

    private fun writeHeader(dataSize: Long) {
        val byteRate = sampleRate * bytesPerFrame
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt((36 + dataSize).coerceAtMost(0xFFFFFFFFL).toInt())
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16)
        header.putShort(1) // PCM
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(byteRate)
        header.putShort(bytesPerFrame.toShort())
        header.putShort((bytesPerSample * 8).toShort())
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(dataSize.coerceAtMost(0xFFFFFFFFL).toInt())
        out.write(header.array())
    }

    override fun writePcm(data: ByteArray, offset: Int, length: Int, frames: Int) {
        check(!finished)
        out.write(data, offset, length)
        dataBytes += length
    }

    override fun finish() {
        if (finished) return
        finished = true
        out.flush()
        out.close()
        RandomAccessFile(file, "rw").use { raf ->
            val riffSize = (file.length() - 8).coerceAtMost(0xFFFFFFFFL).toInt()
            raf.seek(4)
            raf.write(intToLittleEndian(riffSize))
            raf.seek(40)
            raf.write(intToLittleEndian(dataBytes.coerceAtMost(0xFFFFFFFFL).toInt()))
        }
    }

    override val finalLength: Long
        get() = if (finished) file.length() else 44L + dataBytes

    override fun close() {
        if (!finished) runCatching { out.close() }
    }

    private fun intToLittleEndian(value: Int): ByteArray =
        byteArrayOf(value.toByte(), (value shr 8).toByte(), (value shr 16).toByte(), (value shr 24).toByte())
}

/**
 * Streams ALAC-decoded PCM into Android's platform FLAC encoder (`c2.android.flac.encoder`) and
 * wraps the encoded frames in a native FLAC stream with a complete STREAMINFO header
 * (sample rate, channels, bit depth, total samples and the MD5 of the raw PCM).
 *
 * 16-bit sources go in as PCM_16; 20/24-bit sources are converted to float (Q8.23) so the encoder
 * emits 24-bit FLAC frames. FLAC has no 32-bit encoder on Android; callers use WAV for that.
 */
@OptIn(UnstableApi::class)
class FlacPcmOutput(
    target: File,
    private val sampleRate: Int,
    private val channels: Int,
    /** Bytes per sample of the incoming PCM: 2 (16-bit) or 3 (20/24-bit). */
    inputBytesPerSample: Int,
) : PcmOutput {
    override val file: File = target
    private val inputBits: Int = inputBytesPerSample * 8
    private val flacBits: Int = if (inputBytesPerSample >= 3) 24 else 16
    private val useFloat: Boolean = flacBits == 24
    private val bytesPerInputFrame = channels * inputBytesPerSample
    private val encoderFrameBytes = channels * if (useFloat) 4 else 2

    private val out = FileOutputStream(target)
    private val md5 = MessageDigest.getInstance("MD5")
    private var totalFrames = 0L
    private var bytesWritten = 0L
    private var headerWritten = false
    private var streamInfoOffset = 8
    private var finished = false
    private var eosSeen = false
    private var released = false

    private val codec: MediaCodec
    private val info = MediaCodec.BufferInfo()
    private var pending: ByteArray = ByteArray(0)
    private var pendingSize = 0
    private val scratchFloats: ByteBuffer?
    private val pendingLock = Any()

    init {
        if (inputBytesPerSample != 2 && inputBytesPerSample != 3) {
            throw IOException("FLAC encoder does not support $inputBits-bit input")
        }
        val format = MediaFormat.createAudioFormat(MimeTypes.AUDIO_FLAC, sampleRate, channels).apply {
            setInteger(
                MediaFormat.KEY_PCM_ENCODING,
                if (useFloat) AudioFormat.ENCODING_PCM_FLOAT else AudioFormat.ENCODING_PCM_16BIT,
            )
        }
        try {
            codec = MediaCodec.createEncoderByType(MimeTypes.AUDIO_FLAC)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
        } catch (error: Throwable) {
            runCatching { out.close() }
            throw IOException("Could not start the FLAC encoder: ${error.message}", error)
        }
        scratchFloats = if (useFloat) ByteBuffer.allocate(4096 * channels * 4).order(ByteOrder.LITTLE_ENDIAN) else null
    }

    override fun writePcm(data: ByteArray, offset: Int, length: Int, frames: Int) {
        check(!finished)
        if (length <= 0) return
        md5.update(data, offset, length)
        if (!useFloat) {
            feed(data, offset, length, frames)
        } else {
            val buffer = scratchFloats!!
            val chunkFrames = 4096
            var inAt = offset
            var remainingFrames = frames
            while (remainingFrames > 0) {
                val take = minOf(chunkFrames, remainingFrames)
                buffer.clear()
                var at = inAt
                val sampleCount = take * channels
                for (i in 0 until sampleCount) {
                    val v = (data[at].toInt() and 0xFF) or
                        ((data[at + 1].toInt() and 0xFF) shl 8) or
                        (data[at + 2].toInt() shl 16)
                    buffer.putFloat(v / 8388608f)
                    at += 3
                }
                feed(buffer.array(), 0, buffer.position(), take)
                inAt = at
                remainingFrames -= take
            }
        }
    }

    private fun feed(bytes: ByteArray, offset: Int, length: Int, frames: Int) {
        synchronized(pendingLock) {
            totalFrames += frames
        }
        if (length == 0) return
        ensurePending(pendingSize + length)
        System.arraycopy(bytes, offset, pending, pendingSize, length)
        pendingSize += length
        pumpInput()
    }

    private fun ensurePending(size: Int) {
        if (pending.size >= size) return
        var newSize = maxOf(pending.size * 2, 64 * 1024)
        while (newSize < size) newSize *= 2
        pending = pending.copyOf(newSize)
    }

    private fun pumpInput() {
        while (pendingSize > 0) {
            val inputIndex = try {
                codec.dequeueInputBuffer(TIMEOUT_US)
            } catch (error: Throwable) {
                throw IOException("FLAC encoder input failed: ${error.message}", error)
            }
            if (inputIndex < 0) {
                drain(blocking = false)
                continue
            }
            val buffer = codec.getInputBuffer(inputIndex)
                ?: throw IOException("FLAC encoder returned no input buffer")
            buffer.clear()
            val capacity = buffer.capacity()
            val take = minOf(pendingSize, (capacity / encoderFrameBytes) * encoderFrameBytes)
            if (take <= 0) throw IOException("FLAC encoder input buffer too small ($capacity bytes)")
            buffer.put(pending, 0, take)
            val ptsUs = synchronized(pendingLock) {
                // Presentation timestamp of the first frame in this buffer.
                val queuedFrames = totalFrames - pendingSize / encoderFrameBytes
                queuedFrames * 1_000_000L / sampleRate
            }
            try {
                codec.queueInputBuffer(inputIndex, 0, take, ptsUs, 0)
            } catch (error: Throwable) {
                throw IOException("FLAC encoder queue failed: ${error.message}", error)
            }
            System.arraycopy(pending, take, pending, 0, pendingSize - take)
            pendingSize -= take
            drain(blocking = false)
        }
    }

    private fun captureHeader(codecConfig: ByteArray) {
        if (headerWritten) return
        val prefix = if (codecConfig.size >= 42 && String(codecConfig, 0, 4, Charsets.US_ASCII) == "fLaC") {
            codecConfig
        } else {
            // Encoder CSD missing the stream marker: wrap it or synthesize a minimal STREAMINFO.
            synthesizeHeader()
        }
        val streamInfo = 8
        if (prefix.size >= streamInfo + 34) {
            val sr = ((prefix[streamInfo + 10].toInt() and 0xFF) shl 12) or
                ((prefix[streamInfo + 11].toInt() and 0xFF) shl 4) or
                ((prefix[streamInfo + 12].toInt() and 0xF0) ushr 4)
            val ch = ((prefix[streamInfo + 12].toInt() and 0x0E) ushr 1) + 1
            val bits = (((prefix[streamInfo + 12].toInt() and 0x01) shl 4) or
                ((prefix[streamInfo + 13].toInt() and 0xF0) ushr 4)) + 1
            if (sr != 0 && sr != sampleRate) throw IOException("FLAC encoder sample rate $sr != $sampleRate")
            if (ch != channels) throw IOException("FLAC encoder channels $ch != $channels")
            if (bits != 0 && bits != flacBits) {
                throw IOException("FLAC encoder bit depth $bits != $flacBits")
            }
        }
        out.write(prefix)
        bytesWritten += prefix.size
        streamInfoOffset = streamInfo
        headerWritten = true
    }

    private fun synthesizeHeader(): ByteArray {
        val header = ByteArray(42)
        "fLaC".toByteArray(Charsets.US_ASCII).copyInto(header, 0)
        header[4] = 0x80.toByte() // last metadata block, STREAMINFO
        header[5] = 0
        header[6] = 0
        header[7] = 34
        val si = 8
        header[si] = 0x10 // min block size 4096
        header[si + 1] = 0
        header[si + 2] = 0x10 // max block size 4096
        header[si + 3] = 0
        val config = (sampleRate.toLong() shl 44) or
            ((channels - 1).toLong() shl 41) or
            ((flacBits - 1).toLong() shl 36)
        for (i in 0 until 8) {
            header[si + 10 + i] = (config ushr (56 - 8 * i)).toByte()
        }
        return header
    }

    private fun drain(blocking: Boolean) {
        var emptyWaits = 0
        while (true) {
            val outputIndex = try {
                codec.dequeueOutputBuffer(info, if (blocking) TIMEOUT_US else 0L)
            } catch (error: Throwable) {
                throw IOException("FLAC encoder output failed: ${error.message}", error)
            }
            when {
                outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!blocking || ++emptyWaits >= 100) return
                }
                outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    val outFormat = codec.outputFormat
                    outFormat.getByteBuffer("csd-0")?.let { csd ->
                        val bytes = ByteArray(csd.remaining())
                        csd.get(bytes)
                        captureHeader(bytes)
                    }
                }
                outputIndex >= 0 -> {
                    val buffer = codec.getOutputBuffer(outputIndex)
                    if (buffer != null) {
                        buffer.position(info.offset)
                        buffer.limit(info.offset + info.size)
                        if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) {
                            if (info.size > 0) {
                                val csd = ByteArray(info.size)
                                buffer.get(csd)
                                captureHeader(csd)
                            }
                        } else {
                            if (!headerWritten) captureHeader(synthesizeHeader())
                            if (info.size > 0) {
                                val chunk = ByteArray(info.size)
                                buffer.get(chunk)
                                out.write(chunk)
                                bytesWritten += chunk.size
                            }
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                                eosSeen = true
                            }
                        }
                    }
                    codec.releaseOutputBuffer(outputIndex, false)
                    if (eosSeen) return
                }
            }
        }
    }

    override fun finish() {
        if (finished) return
        finished = true
        try {
            if (!headerWritten) captureHeader(synthesizeHeader())
            // Flush any frames still waiting in the encoder with an end-of-stream marker.
            var queuedEos = false
            var attempts = 0
            while (!eosSeen && attempts < 500) {
                if (!queuedEos) {
                    val idx = codec.dequeueInputBuffer(TIMEOUT_US)
                    if (idx >= 0) {
                        val ptsUs = synchronized(pendingLock) { totalFrames } * 1_000_000L / sampleRate
                        codec.queueInputBuffer(idx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        queuedEos = true
                    }
                }
                drain(blocking = true)
                attempts++
            }
            if (!eosSeen) throw IOException("FLAC encoder did not signal end of stream")
        } catch (error: Throwable) {
            throw if (error is IOException) error else IOException("FLAC encoder finalization failed: ${error.message}", error)
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            released = true
            runCatching { out.flush() }
            runCatching { out.close() }
        }
        patchStreamInfo()
    }

    private fun patchStreamInfo() {
        val digest = md5.digest()
        val frames = synchronized(pendingLock) { totalFrames }
        RandomAccessFile(file, "rw").use { raf ->
            val config = (sampleRate.toLong() shl 44) or
                ((channels - 1).toLong() shl 41) or
                ((flacBits - 1).toLong() shl 36)
            val total = frames.coerceAtMost((1L shl 36) - 1)
            raf.seek((streamInfoOffset + 10).toLong())
            raf.writeLong(config or total)
            raf.seek((streamInfoOffset + 18).toLong())
            raf.write(digest)
        }
    }

    override val finalLength: Long
        get() = file.length()

    override fun close() {
        if (!released) {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            released = true
        }
        runCatching { out.close() }
    }

    private companion object {
        const val TIMEOUT_US = 10_000L
    }
}

internal fun pcmOutputFor(
    format: LosslessOutputFormat,
    target: File,
    sampleRate: Int,
    channels: Int,
    bytesPerSample: Int,
): PcmOutput = when (format) {
    LosslessOutputFormat.FLAC -> FlacPcmOutput(target, sampleRate, channels, bytesPerSample)
    LosslessOutputFormat.WAV -> WavPcmOutput(target, sampleRate, channels, bytesPerSample)
}
