package com.sonora.music.playback

import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import java.nio.ByteBuffer

/**
 * Media3 bypasses its custom processor chain for float output. Process decoded
 * PCM before that choice so high-resolution playback can keep the float path.
 */
internal class EnhancementAudioSink(
    sink: AudioSink,
    private val processor: SoundEnhancementProcessor,
    private val tailAnalyzer: AudioTailAnalyzer? = null,
    private val onFormatConfigured: (AudioProcessor.AudioFormat?) -> Unit = {},
    private val onSupportChanged: (Boolean) -> Unit,
) : ForwardingAudioSink(sink) {
    private var supported = false
    private var pending: ByteBuffer? = null
    private var pendingTimeUs = 0L
    private var tailTimeUs = 0L
    private var draining = false
    private var sampleRate = 1
    private var bytesPerFrame = 1

    override fun configure(audioSinkConfig: AudioSink.AudioSinkConfig) {
        val format = audioSinkConfig.format
        val pcm = AudioProcessor.AudioFormat(format.sampleRate, format.channelCount, format.pcmEncoding)
        supported = format.sampleMimeType == MimeTypes.AUDIO_RAW && SoundEnhancementProcessor.supports(pcm)
        onFormatConfigured(pcm.takeIf { supported })
        super.configure(audioSinkConfig)
        pending = null
        draining = false
        if (supported) {
            sampleRate = pcm.sampleRate
            bytesPerFrame = pcm.bytesPerFrame
            processor.configure(pcm)
            processor.flush(AudioProcessor.StreamMetadata.DEFAULT)
            tailAnalyzer?.configure(pcm)
        } else {
            processor.reset()
            tailAnalyzer?.reset()
        }
        onSupportChanged(supported)
    }

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        if (!supported) return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
        // Analyze each dry PCM buffer exactly once before downstream partial-write retries.
        if (pending == null) {
            tailAnalyzer?.analyze(buffer.duplicate())
            // The first queued frame can belong to the previous decoder buffer.
            val shifted = presentationTimeUs - processor.bufferedFrames * 1_000_000L / sampleRate
            pendingTimeUs = if (presentationTimeUs >= 0L) shifted.coerceAtLeast(0L) else shifted
        }
        // The downstream sink can consume any prefix and request the same buffer
        // again. Keep its identity even if the user switches modes between writes.
        val output = pending ?: if (processor.bypassIfDisabled()) {
            buffer
        } else {
            processor.queueInput(buffer.duplicate())
            processor.output
        }
        if (pending == null) {
            tailTimeUs = pendingTimeUs + (output.remaining() / bytesPerFrame) * 1_000_000L / sampleRate
        }
        if (!output.hasRemaining()) {
            buffer.position(buffer.limit())
            return true
        }
        pending = output
        val consumed = super.handleBuffer(output, pendingTimeUs, encodedAccessUnitCount)
        if (output !== buffer) {
            // Draining on a switch to Classic can produce more bytes than this input owns.
            buffer.position(if (consumed) buffer.limit() else maxOf(buffer.position(), buffer.limit() - output.remaining()))
        }
        if (consumed) pending = null
        return consumed
    }

    override fun playToEndOfStream() {
        if (supported && !draining && processor.bufferedFrames > 0) {
            draining = true
            processor.queueEndOfStream()
            pending = processor.output
        }
        if (draining) {
            val tail = pending
            if (tail != null && !super.handleBuffer(tail, tailTimeUs, 1)) return
            pending = null
            draining = false
        }
        super.playToEndOfStream()
    }

    override fun isEnded(): Boolean = !draining && processor.bufferedFrames == 0 && super.isEnded()

    override fun flush() {
        draining = false
        pending = null
        if (supported) processor.flush(AudioProcessor.StreamMetadata.DEFAULT)
        tailAnalyzer?.reset()
        super.flush()
    }

    override fun reset() {
        draining = false
        pending = null
        supported = false
        processor.reset()
        tailAnalyzer?.reset()
        onSupportChanged(false)
        super.reset()
    }
}
