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

    override fun configure(audioSinkConfig: AudioSink.AudioSinkConfig) {
        val format = audioSinkConfig.format
        val pcm = AudioProcessor.AudioFormat(format.sampleRate, format.channelCount, format.pcmEncoding)
        supported = format.sampleMimeType == MimeTypes.AUDIO_RAW && SoundEnhancementProcessor.supports(pcm)
        onFormatConfigured(pcm.takeIf { supported })
        super.configure(audioSinkConfig)
        pending = null
        if (supported) {
            processor.configure(pcm)
            processor.flush(AudioProcessor.StreamMetadata.DEFAULT)
            tailAnalyzer?.configure(pcm)
        } else {
            tailAnalyzer?.reset()
        }
        onSupportChanged(supported)
    }

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        if (!supported) return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
        // Analyze each dry PCM buffer exactly once before downstream partial-write retries.
        if (pending == null) {
            tailAnalyzer?.analyze(buffer.duplicate())
        }
        // The downstream sink can consume any prefix and request the same buffer
        // again. Keep its identity even if the user switches modes between writes.
        val output = pending ?: if (processor.bypassIfDisabled()) {
            buffer
        } else {
            processor.queueInput(buffer.duplicate())
            processor.output
        }
        pending = output
        val consumed = super.handleBuffer(output, presentationTimeUs, encodedAccessUnitCount)
        if (output !== buffer) buffer.position(buffer.limit() - output.remaining())
        if (consumed) pending = null
        return consumed
    }

    override fun flush() {
        pending = null
        if (supported) processor.flush(AudioProcessor.StreamMetadata.DEFAULT)
        tailAnalyzer?.reset()
        super.flush()
    }

    override fun reset() {
        pending = null
        supported = false
        processor.reset()
        tailAnalyzer?.reset()
        onSupportChanged(false)
        super.reset()
    }
}
