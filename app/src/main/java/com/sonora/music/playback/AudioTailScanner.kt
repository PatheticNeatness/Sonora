package com.sonora.music.playback

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Build
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.nio.ByteOrder

/**
 * Proactively scans the last ~45 seconds of a plain unencrypted local audio file (e.g. offline
 * FLAC/WAV/M4A download or cached lossless transcode) to detect trailing silence or white noise
 * before the playhead reaches it, allowing the progress bar to highlight the tail ahead of time
 * and crossfades to start at the true musical ending.
 */
internal suspend fun scanLocalAudioTail(
    file: File,
    knownDurationMs: Long = 0L,
): ScannedAudioTail? {
    if (!file.isFile || file.length() <= 0L) return null
    val ext = file.extension.lowercase()
    if (ext == "m3u8" || ext == "m4s") return null

    val extractor = MediaExtractor()
    var codec: MediaCodec? = null
    try {
        extractor.setDataSource(file.absolutePath)
        var audioTrackIndex = -1
        var format: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val candidate = extractor.getTrackFormat(i)
            val mime = candidate.getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith("audio/")) {
                audioTrackIndex = i
                format = candidate
                break
            }
        }
        val audioFormat = format ?: return null
        val mime = audioFormat.getString(MediaFormat.KEY_MIME) ?: return null
        val durationUs = when {
            audioFormat.containsKey(MediaFormat.KEY_DURATION) -> audioFormat.getLong(MediaFormat.KEY_DURATION)
            knownDurationMs > 0L -> knownDurationMs * 1_000L
            else -> 0L
        }
        val totalDurationMs = (durationUs / 1_000L).takeIf { it > 0L } ?: knownDurationMs
        if (totalDurationMs < AudioTailAnalyzer.MIN_TRACK_DURATION_FOR_TAIL_MS) return null

        extractor.selectTrack(audioTrackIndex)
        val scanWindowUs = 45_000_000L
        val seekTargetUs = (durationUs - scanWindowUs).coerceAtLeast(0L)
        if (seekTargetUs > 0L) {
            extractor.seekTo(seekTargetUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        }

        val decoder = MediaCodec.createDecoderByType(mime)
        codec = decoder
        decoder.configure(audioFormat, null, null, 0)
        decoder.start()

        var sampleRate = if (audioFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
            audioFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        } else 44_100
        var channels = if (audioFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
            audioFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        } else 2
        var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT

        var stride = (sampleRate / 44_100).coerceAtLeast(1)
        var effectiveRate = (sampleRate / stride).coerceAtLeast(1)
        var windowSamples = FloatArray((effectiveRate / 20).coerceIn(256, 4_096))
        var windowFill = 0
        var strideCounter = 0
        var windowStartMs = -1L
        var lastRmsDb: Float? = null
        val windows = ArrayList<ClassifiedTailWindow>(1_024)

        val bufferInfo = MediaCodec.BufferInfo()
        var inputDone = false
        var outputDone = false
        var iterations = 0
        val maxIterations = 24_000

        while (!outputDone && iterations++ < maxIterations) {
            if (iterations % 32 == 0) currentCoroutineContext().ensureActive()

            if (!inputDone) {
                val inputIndex = decoder.dequeueInputBuffer(5_000L)
                if (inputIndex >= 0) {
                    val inputBuf = decoder.getInputBuffer(inputIndex)
                    if (inputBuf != null) {
                        val read = extractor.readSampleData(inputBuf, 0)
                        if (read < 0) {
                            decoder.queueInputBuffer(inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val ptsUs = extractor.sampleTime.coerceAtLeast(0L)
                            decoder.queueInputBuffer(inputIndex, 0, read, ptsUs, 0)
                            extractor.advance()
                        }
                    }
                }
            }

            val outputIndex = decoder.dequeueOutputBuffer(bufferInfo, 5_000L)
            when {
                outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    val outFmt = decoder.outputFormat
                    if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8_000)
                    }
                    if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                        outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)
                    ) {
                        pcmEncoding = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                    }
                    stride = (sampleRate / 44_100).coerceAtLeast(1)
                    effectiveRate = (sampleRate / stride).coerceAtLeast(1)
                    windowSamples = FloatArray((effectiveRate / 20).coerceIn(256, 4_096))
                    windowFill = 0
                    strideCounter = 0
                }
                outputIndex >= 0 -> {
                    val outBuf = decoder.getOutputBuffer(outputIndex)
                    if (outBuf != null && bufferInfo.size > 0) {
                        val slice = outBuf.duplicate().apply {
                            position(bufferInfo.offset)
                            limit(bufferInfo.offset + bufferInfo.size)
                            order(ByteOrder.LITTLE_ENDIAN)
                        }
                        val bytesPerSample = when (pcmEncoding) {
                            AudioFormat.ENCODING_PCM_FLOAT -> 4
                            AudioFormat.ENCODING_PCM_24BIT_PACKED -> 3
                            AudioFormat.ENCODING_PCM_32BIT -> 4
                            else -> 2
                        }
                        val frameBytes = bytesPerSample * channels
                        val frames = slice.remaining() / frameBytes.coerceAtLeast(1)
                        val bufStartMs = (bufferInfo.presentationTimeUs / 1_000L).coerceAtLeast(0L)
                        val windowDurationMs = ((windowSamples.size * 1000L) / effectiveRate).coerceAtLeast(20L)

                        for (frame in 0 until frames) {
                            var mono = 0f
                            for (ch in 0 until channels) {
                                mono += when (pcmEncoding) {
                                    AudioFormat.ENCODING_PCM_FLOAT -> slice.float.let { if (it.isFinite()) it.coerceIn(-4f, 4f) else 0f }
                                    AudioFormat.ENCODING_PCM_24BIT_PACKED -> ((slice.get().toInt() and 255) or (slice.short.toInt() shl 8)) / 8388608f
                                    AudioFormat.ENCODING_PCM_32BIT -> slice.int / 2147483648f
                                    else -> slice.short / 32768f
                                }
                            }
                            if (channels > 1) mono /= channels

                            if (strideCounter == 0) {
                                if (windowFill == 0) {
                                    windowStartMs = bufStartMs + (frame * 1000L) / sampleRate
                                }
                                windowSamples[windowFill++] = mono
                                if (windowFill >= windowSamples.size) {
                                    val metrics = classifyPcmWindow(windowSamples, windowSamples.size, lastRmsDb)
                                    lastRmsDb = metrics.rmsDb
                                    windows += ClassifiedTailWindow(
                                        startMs = windowStartMs.coerceAtLeast(0L),
                                        durationMs = windowDurationMs,
                                        kind = metrics.kind,
                                    )
                                    windowFill = 0
                                }
                            }
                            strideCounter++
                            if (strideCounter >= stride) strideCounter = 0
                        }
                    }
                    decoder.releaseOutputBuffer(outputIndex, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                }
            }
        }

        if (windowFill >= 64) {
            val metrics = classifyPcmWindow(windowSamples, windowFill, lastRmsDb)
            val tailMs = ((windowFill * 1000L) / effectiveRate).coerceAtLeast(10L)
            windows += ClassifiedTailWindow(
                startMs = windowStartMs.coerceAtLeast(0L),
                durationMs = tailMs,
                kind = metrics.kind,
            )
        }
        return findTrailingTail(windows, totalDurationMs)
    } catch (cancel: kotlinx.coroutines.CancellationException) {
        throw cancel
    } catch (_: Throwable) {
        return null
    } finally {
        try {
            codec?.stop()
        } catch (_: Throwable) {
        }
        try {
            codec?.release()
        } catch (_: Throwable) {
        }
        try {
            extractor.release()
        } catch (_: Throwable) {
        }
    }
}
