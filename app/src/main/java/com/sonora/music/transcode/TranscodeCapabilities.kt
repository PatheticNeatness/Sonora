package com.sonora.music.transcode

import android.media.MediaCodecList
import android.media.MediaDrm
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil

/** Container/codec that on-device lossless transcoding produces. */
enum class LosslessOutputFormat(val label: String, val extension: String) {
    FLAC("FLAC", "flac"),
    WAV("WAV (24-bit PCM)", "wav"),
}

data class TranscodeCapabilities(
    /** A platform/OEM `audio/alac` decoder exists (raw ALAC HLS can play directly). */
    val nativeAlacDecoder: Boolean,
    /** The passthrough `audio/raw` decoder exists; used both as the Widevine decrypt-only codec and for PCM playback. */
    val rawDecoder: Boolean,
    val flacEncoder: Boolean,
    val flacDecoder: Boolean,
    val widevine: Boolean,
) {
    /**
     * Apple's Widevine ALAC stream is decrypted through the framework passthrough codec
     * (`c2.android.raw.decoder` + MediaCrypto), decoded in-app, and written to FLAC (or WAV when
     * the FLAC encoder/decoder is missing).
     */
    val supportsLosslessTranscode: Boolean
        get() = widevine && rawDecoder

    val preferredOutput: LosslessOutputFormat?
        get() = when {
            flacEncoder && flacDecoder -> LosslessOutputFormat.FLAC
            rawDecoder -> LosslessOutputFormat.WAV
            else -> null
        }

    /** Lossless / Hi-Res Lossless tiers can be offered to the user on this device. */
    val losslessPlayable: Boolean
        get() = nativeAlacDecoder || supportsLosslessTranscode

    companion object {
        @Volatile
        private var cached: TranscodeCapabilities? = null

        /** Capabilities of the current device; avoid calling on the main thread for the first time if hot paths matter. */
        fun current(): TranscodeCapabilities = cached ?: probe().also { cached = it }

        fun probe(): TranscodeCapabilities = TranscodeCapabilities(
            nativeAlacDecoder = hasDecoder(MimeTypes.AUDIO_ALAC),
            rawDecoder = rawDecoderAvailable(),
            flacEncoder = hasEncoder(MimeTypes.AUDIO_FLAC),
            flacDecoder = hasDecoder(MimeTypes.AUDIO_FLAC),
            widevine = runCatching { MediaDrm.isCryptoSchemeSupported(C.WIDEVINE_UUID) }.getOrDefault(false),
        )

        @OptIn(UnstableApi::class)
        fun rawDecoderAvailable(): Boolean = runCatching {
            MediaCodecUtil.getDecoderInfos(MimeTypes.AUDIO_RAW, /* secure = */ false, /* tunneling = */ false)
                .any { !it.name.contains("secure", ignoreCase = true) }
        }.getOrDefault(false)

        @OptIn(UnstableApi::class)
        fun hasDecoder(mime: String): Boolean = runCatching {
            MediaCodecUtil.getDecoderInfos(mime, /* secure = */ false, /* tunneling = */ false).isNotEmpty()
        }.getOrDefault(false)

        fun hasEncoder(mime: String): Boolean = runCatching {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { info ->
                info.isEncoder && info.supportedTypes.any { it.equals(mime, ignoreCase = true) }
            }
        }.getOrDefault(false)
    }
}
