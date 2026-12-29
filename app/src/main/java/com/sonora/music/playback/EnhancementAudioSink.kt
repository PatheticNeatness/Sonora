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
    private val onFormatConfigured: (sampleRateHz: Int) -> Unit = {},
    private val onSupportChanged: (Boolean) -> Unit,
) : ForwardingAudioSink(sink) {
    private var supported = false
    private var pending: ByteBuffer? = null

    override fun configure(audioSinkConfig: AudioSink.AudioSinkConfig) {
        val format = audioSinkConfig.format
        if (format.sampleRate > 0) {
            onFormatConfigured(format.sampleRate)
        }
        super.configure(audioSinkConfig)
        val pcm = AudioProcessor.AudioFormat(format.sampleRate, format.channelCount, format.pcmEncoding)
        supported = format.sampleMimeType == MimeTypes.AUDIO_RAW && SoundEnhancementProcessor.supports(pcm)
        pending = null
        if (supported) {
            processor.configure(pcm)
            processor.flush(AudioProcessor.StreamMetadata.DEFAULT)
        }
        onSupportChanged(supported)
    }

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        if (!supported) return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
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
        super.flush()
    }

    override fun reset() {
        pending = null
        supported = false
        processor.reset()
        onSupportChanged(false)
        super.reset()
    }
}
