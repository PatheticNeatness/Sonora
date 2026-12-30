package com.sonora.music.playback

import android.content.Context
import android.media.AudioAttributes as AndroidAudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.os.Build
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.annotation.RequiresApi
import com.sonora.music.core.AudioQualityInfo
import com.sonora.music.ui.SonoraStrings

internal data class ActiveOutputRouteInfo(
    val deviceLabel: String,
    val routeFormatSummary: String?,
    val supportedCodecsSummary: String? = null,
    val hardwareCapabilitiesSummary: String? = null,
    val bitPerfectPreferred: Boolean = false,
    val isBluetoothA2dp: Boolean = false,
)

/**
 * Android's `AudioDeviceInfo` for Bluetooth A2DP reports a virtual 16-bit / 48 kHz HAL stub
 * regardless of the real system-negotiated A2DP codec (LDAC 24-bit/96 kHz, LHDC, aptX, AAC).
 * Detecting this placeholder avoids showing misleading "PCM 16-bit · 48 kHz" claims to the user.
 */
internal fun isBluetoothA2dpPlaceholder(
    encodings: IntArray,
    sampleRates: IntArray,
): Boolean {
    val nonZeroEncodings = encodings.filter { it != AudioFormat.ENCODING_INVALID }
    val onlyBasicPcm16 = nonZeroEncodings.isEmpty() ||
        nonZeroEncodings.all { it == AudioFormat.ENCODING_PCM_16BIT }
    val positiveRates = sampleRates.filter { it > 0 }
    val onlyStubRate = positiveRates.isEmpty() || positiveRates.all { it <= 48_000 }
    return onlyBasicPcm16 && onlyStubRate
}

internal data class MixerCandidate(
    val encoding: Int,
    val sampleRate: Int,
    val bitPerfect: Boolean,
)

/**
 * Selects the highest-fidelity mixer configuration for a connected Hi-Res USB/digital output.
 * Prefers a bit-perfect exact sample-rate match when DSP effects are off, otherwise prefers the
 * highest PCM precision matching the track's native sample rate (or the highest integer-multiple /
 * max available rate without unnecessary downsampling).
 */
internal fun selectPreferredMixerCandidate(
    candidates: List<MixerCandidate>,
    desiredSampleRate: Int,
    bitPerfectAllowed: Boolean,
): MixerCandidate? {
    if (candidates.isEmpty() || desiredSampleRate <= 0) return null
    val usable = candidates.filter { it.sampleRate > 0 && pcmEncodingRank(it.encoding) > 0 }
    if (usable.isEmpty()) return null

    fun score(c: MixerCandidate): Long {
        val exactRate = if (c.sampleRate == desiredSampleRate) 1 else 0
        val preservesRate = if (c.sampleRate >= desiredSampleRate) 1 else 0
        val integerMultiple = if (c.sampleRate >= desiredSampleRate && c.sampleRate % desiredSampleRate == 0) 1 else 0
        val bitPerfectBonus = if (bitPerfectAllowed && c.bitPerfect) 1 else 0
        val encRank = pcmEncodingRank(c.encoding)
        val rateCloseness = if (c.sampleRate >= desiredSampleRate) {
            (500_000 - (c.sampleRate - desiredSampleRate)).coerceAtLeast(0)
        } else {
            c.sampleRate
        }
        return (exactRate.toLong() shl 44) or
            (bitPerfectBonus.toLong() shl 42) or
            (preservesRate.toLong() shl 40) or
            (integerMultiple.toLong() shl 38) or
            (encRank.toLong() shl 32) or
            rateCloseness.toLong()
    }

    val eligible = usable.filter { !it.bitPerfect || (bitPerfectAllowed && it.sampleRate == desiredSampleRate) }
    return eligible.maxByOrNull(::score)
}

internal fun pcmEncodingRank(encoding: Int): Int = when (encoding) {
    AudioFormat.ENCODING_PCM_FLOAT -> 4
    AudioFormat.ENCODING_PCM_32BIT -> 3
    AudioFormat.ENCODING_PCM_24BIT_PACKED -> 2
    AudioFormat.ENCODING_PCM_16BIT -> 1
    else -> 0
}

internal fun formatAndroidPcmEncoding(encoding: Int): String? = when (encoding) {
    AudioFormat.ENCODING_PCM_FLOAT -> "PCM Float 32-bit"
    AudioFormat.ENCODING_PCM_32BIT -> "PCM 32-bit"
    AudioFormat.ENCODING_PCM_24BIT_PACKED -> "PCM 24-bit"
    AudioFormat.ENCODING_PCM_16BIT -> "PCM 16-bit"
    AudioFormat.ENCODING_AAC_LC -> "AAC"
    AudioFormat.ENCODING_OPUS -> "Opus"
    else -> null
}

internal fun formatHardwareEncodingLabel(encoding: Int): String? = when (encoding) {
    AudioFormat.ENCODING_PCM_16BIT -> "PCM 16-bit"
    AudioFormat.ENCODING_PCM_24BIT_PACKED -> "PCM 24-bit"
    AudioFormat.ENCODING_PCM_32BIT -> "PCM 32-bit"
    AudioFormat.ENCODING_PCM_FLOAT -> "PCM Float 32-bit"
    AudioFormat.ENCODING_DSD -> "DSD"
    AudioFormat.ENCODING_AAC_LC -> "AAC"
    AudioFormat.ENCODING_AAC_HE_V1, AudioFormat.ENCODING_AAC_HE_V2 -> "HE-AAC"
    AudioFormat.ENCODING_AAC_XHE -> "xHE-AAC"
    AudioFormat.ENCODING_OPUS -> "Opus"
    AudioFormat.ENCODING_MP3 -> "MP3"
    AudioFormat.ENCODING_E_AC3_JOC -> "Dolby Atmos"
    AudioFormat.ENCODING_E_AC3 -> "Dolby Digital Plus"
    AudioFormat.ENCODING_AC3 -> "Dolby Digital"
    AudioFormat.ENCODING_DOLBY_TRUEHD -> "Dolby TrueHD"
    AudioFormat.ENCODING_DOLBY_MAT -> "Dolby MAT"
    AudioFormat.ENCODING_AC4 -> "Dolby AC-4"
    AudioFormat.ENCODING_DTS_UHD_P1, AudioFormat.ENCODING_DTS_UHD_P2 -> "DTS:X"
    AudioFormat.ENCODING_DTS_HD_MA -> "DTS-HD MA"
    AudioFormat.ENCODING_DTS_HD -> "DTS-HD"
    AudioFormat.ENCODING_DTS -> "DTS"
    AudioFormat.ENCODING_MPEGH_BL_L3,
    AudioFormat.ENCODING_MPEGH_BL_L4,
    AudioFormat.ENCODING_MPEGH_LC_L3,
    AudioFormat.ENCODING_MPEGH_LC_L4 -> "MPEG-H 3D"
    AudioFormat.ENCODING_IEC61937 -> "IEC61937"
    else -> null
}

internal fun formatSupportedHardwareCodecs(
    encodings: IntArray,
    isBluetoothA2dp: Boolean = false,
    isBleAudio: Boolean = false,
    bluetoothA2dpNote: String? = null,
): String? {
    val pcmDepths = mutableListOf<String>()
    if (AudioFormat.ENCODING_PCM_16BIT in encodings) pcmDepths += "16"
    if (AudioFormat.ENCODING_PCM_24BIT_PACKED in encodings) pcmDepths += "24"
    if (AudioFormat.ENCODING_PCM_32BIT in encodings) pcmDepths += "32"
    val hasFloat = AudioFormat.ENCODING_PCM_FLOAT in encodings

    val parts = LinkedHashSet<String>()
    if (isBleAudio) {
        parts += "LC3 (LE Audio)"
    }
    if (pcmDepths.isNotEmpty()) {
        val grouped = "PCM ${pcmDepths.joinToString("/")}-bit"
        parts += if (hasFloat) "$grouped, Float 32-bit" else grouped
    } else if (hasFloat) {
        parts += "PCM Float 32-bit"
    }

    val nonPcmOrder = intArrayOf(
        AudioFormat.ENCODING_DSD,
        AudioFormat.ENCODING_DOLBY_TRUEHD,
        AudioFormat.ENCODING_E_AC3_JOC,
        AudioFormat.ENCODING_DOLBY_MAT,
        AudioFormat.ENCODING_E_AC3,
        AudioFormat.ENCODING_AC3,
        AudioFormat.ENCODING_AC4,
        AudioFormat.ENCODING_DTS_UHD_P1,
        AudioFormat.ENCODING_DTS_UHD_P2,
        AudioFormat.ENCODING_DTS_HD_MA,
        AudioFormat.ENCODING_DTS_HD,
        AudioFormat.ENCODING_DTS,
        AudioFormat.ENCODING_MPEGH_BL_L3,
        AudioFormat.ENCODING_MPEGH_BL_L4,
        AudioFormat.ENCODING_MPEGH_LC_L3,
        AudioFormat.ENCODING_MPEGH_LC_L4,
        AudioFormat.ENCODING_AAC_LC,
        AudioFormat.ENCODING_AAC_HE_V1,
        AudioFormat.ENCODING_AAC_HE_V2,
        AudioFormat.ENCODING_AAC_XHE,
        AudioFormat.ENCODING_OPUS,
        AudioFormat.ENCODING_MP3,
        AudioFormat.ENCODING_IEC61937,
    )
    for (enc in nonPcmOrder) {
        if (enc in encodings) {
            formatHardwareEncodingLabel(enc)?.let(parts::add)
        }
    }
    if (isBluetoothA2dp && !bluetoothA2dpNote.isNullOrBlank()) {
        parts += bluetoothA2dpNote
    }
    return parts.joinToString(" · ").takeIf { it.isNotBlank() }
}

internal fun formatHardwareCapabilitiesSummary(
    sampleRates: IntArray,
    channelCounts: IntArray,
    strings: SonoraStrings,
    bitPerfectCapable: Boolean = false,
    spatialAudioActive: Boolean = false,
): String? {
    val parts = mutableListOf<String>()
    val distinctRates = sampleRates.filter { it > 0 }.distinct().sorted()
    if (distinctRates.size == 1) {
        parts += AudioQualityInfo.formatSampleRate(distinctRates.first())
    } else if (distinctRates.size > 1) {
        parts += "${AudioQualityInfo.formatSampleRate(distinctRates.first())} – ${AudioQualityInfo.formatSampleRate(distinctRates.last())}"
    }
    val maxChannels = channelCounts.filter { it > 0 }.maxOrNull()
    if (maxChannels != null) {
        parts += when (maxChannels) {
            1 -> strings.channelMono
            2 -> strings.channelStereo
            6 -> "5.1"
            8 -> "7.1"
            else -> strings.channelsText(maxChannels)
        }
    }
    if (bitPerfectCapable) {
        parts += "Bit-Perfect"
    }
    if (spatialAudioActive) {
        parts += strings.outputSpatialAudioBadge
    }
    return parts.joinToString(" · ").takeIf { it.isNotBlank() }
}

private fun mediaAndroidAudioAttributes(): AndroidAudioAttributes =
    AndroidAudioAttributes.Builder()
        .setUsage(AndroidAudioAttributes.USAGE_MEDIA)
        .setContentType(AndroidAudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

private fun isHighResMixerEligibleDevice(device: AudioDeviceInfo): Boolean = when (device.type) {
    AudioDeviceInfo.TYPE_USB_DEVICE,
    AudioDeviceInfo.TYPE_USB_HEADSET,
    AudioDeviceInfo.TYPE_USB_ACCESSORY,
    AudioDeviceInfo.TYPE_HDMI,
    AudioDeviceInfo.TYPE_HDMI_ARC,
    AudioDeviceInfo.TYPE_HDMI_EARC,
    AudioDeviceInfo.TYPE_LINE_DIGITAL -> true
    else -> false
}

/** Media3's float sink converts high-resolution integer PCM to float before AudioTrack. */
internal fun matchesMixerPcm(pcm: AudioProcessor.AudioFormat, encoding: Int, channels: Int): Boolean {
    val outputEncoding = when (pcm.encoding) {
        C.ENCODING_PCM_16BIT -> AudioFormat.ENCODING_PCM_16BIT
        C.ENCODING_PCM_24BIT, C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> AudioFormat.ENCODING_PCM_FLOAT
        else -> return false
    }
    return pcm.channelCount == channels && outputEncoding == encoding
}

@Synchronized
internal fun configurePreferredOutputMixer(
    context: Context,
    pcm: AudioProcessor.AudioFormat?,
    bitPerfectAllowed: Boolean,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
    try {
        configurePreferredOutputMixerApi34(context, pcm, bitPerfectAllowed)
    } catch (error: RuntimeException) {
        Log.w("AudioOutputRoute", "Unable to request preferred mixer", error)
        clearPreferredOutputMixer(context)
    }
}

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
private fun configurePreferredOutputMixerApi34(
    context: Context,
    pcm: AudioProcessor.AudioFormat?,
    bitPerfectAllowed: Boolean,
) {
    val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
    val attrs = mediaAndroidAudioAttributes()
    val device = audioManager.getAudioDevicesForAttributes(attrs).firstOrNull()
    if (device == null || !isHighResMixerEligibleDevice(device) || pcm == null) {
        clearPreferredOutputMixer(context)
        return
    }
    val supported = audioManager.getSupportedMixerAttributes(device)
    val candidates = supported.mapNotNull { mixer ->
        val fmt = mixer.format
        val sr = fmt.sampleRate
        val enc = fmt.encoding
        if (sr <= 0 || pcmEncodingRank(enc) == 0) return@mapNotNull null
        val bitPerfect = mixer.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT
        if (bitPerfect && !matchesMixerPcm(pcm, enc, fmt.channelCount)) return@mapNotNull null
        MixerCandidate(
            encoding = enc,
            sampleRate = sr,
            bitPerfect = bitPerfect,
        ) to mixer
    }
    val chosen = selectPreferredMixerCandidate(
        candidates = candidates.map { it.first },
        desiredSampleRate = pcm.sampleRate,
        bitPerfectAllowed = bitPerfectAllowed,
    )
    val target = candidates.firstOrNull { it.first == chosen }?.second
    val current = audioManager.getPreferredMixerAttributes(attrs, device)
    if (current == target) return
    if (target != null) {
        if (audioManager.setPreferredMixerAttributes(attrs, device, target)) return
        Log.w("AudioOutputRoute", "Preferred mixer rejected, falling back to system routing")
    }
    if (current != null && !audioManager.clearPreferredMixerAttributes(attrs, device)) {
        Log.w("AudioOutputRoute", "Could not clear previous mixer preference")
    }
}

/** Clears any app-requested preferred USB mixer override when playback service shuts down. */
internal fun clearPreferredOutputMixer(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
    clearPreferredOutputMixerApi34(context)
}

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
private fun clearPreferredOutputMixerApi34(context: Context) {
    val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
    val attrs = mediaAndroidAudioAttributes()
    val devices = runCatching { audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }.getOrNull().orEmpty()
    for (device in devices) {
        if (isHighResMixerEligibleDevice(device)) {
            try {
                if (audioManager.getPreferredMixerAttributes(attrs, device) != null &&
                    !audioManager.clearPreferredMixerAttributes(attrs, device)
                ) Log.w("AudioOutputRoute", "Could not clear mixer preference")
            } catch (error: RuntimeException) {
                Log.w("AudioOutputRoute", "Could not clear mixer preference", error)
            }
        }
    }
}

internal fun detectActiveAudioOutputRoute(
    context: Context,
    strings: SonoraStrings,
): ActiveOutputRouteInfo? {
    val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return null
    val attrs = mediaAndroidAudioAttributes()
    val device: AudioDeviceInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        runCatching { audioManager.getAudioDevicesForAttributes(attrs).firstOrNull() }.getOrNull()
    } else {
        null
    } ?: runCatching {
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val priority = listOf(
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_HDMI_EARC,
            AudioDeviceInfo.TYPE_HDMI_ARC,
            AudioDeviceInfo.TYPE_HDMI,
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
        )
        priority.firstNotNullOfOrNull { type -> outputs.firstOrNull { it.type == type } }
            ?: outputs.firstOrNull()
    }.getOrNull() ?: return null

    val rawName = device.productName?.toString()?.trim().orEmpty()
    val isBluetoothA2dp = device.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
        device.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
        device.type == AudioDeviceInfo.TYPE_HEARING_AID
    val isBleAudio = device.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
        device.type == AudioDeviceInfo.TYPE_BLE_SPEAKER
    val isBluetooth = isBluetoothA2dp || isBleAudio

    val typeLabel = when (device.type) {
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        AudioDeviceInfo.TYPE_HEARING_AID -> strings.outputDeviceBluetooth
        AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER -> strings.outputDeviceBleAudio
        AudioDeviceInfo.TYPE_USB_HEADSET -> strings.outputDeviceUsbHeadset
        AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_USB_ACCESSORY -> strings.outputDeviceUsb
        AudioDeviceInfo.TYPE_WIRED_HEADSET -> strings.outputDeviceWiredHeadset
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> strings.outputDeviceWired
        AudioDeviceInfo.TYPE_LINE_DIGITAL -> strings.outputDeviceDigitalLine
        AudioDeviceInfo.TYPE_LINE_ANALOG,
        AudioDeviceInfo.TYPE_AUX_LINE -> strings.outputDeviceLineOut
        AudioDeviceInfo.TYPE_HDMI_EARC -> "HDMI eARC"
        AudioDeviceInfo.TYPE_HDMI_ARC -> "HDMI ARC"
        AudioDeviceInfo.TYPE_HDMI -> "HDMI"
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> strings.outputDeviceSpeaker
        else -> rawName.ifBlank { strings.outputDeviceSpeaker }
    }
    val includeName = rawName.isNotBlank() &&
        !rawName.equals(Build.MODEL, ignoreCase = true) &&
        !rawName.equals(typeLabel, ignoreCase = true) &&
        device.type != AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
    val deviceLabel = when {
        includeName -> "$typeLabel · $rawName"
        device.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER && !Build.MODEL.isNullOrBlank() ->
            "$typeLabel · ${Build.MODEL}"
        else -> typeLabel
    }

    var bitPerfectPreferred = false
    var bitPerfectCapable = false
    val preferredMixerSummary: String? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        val mixer = runCatching { audioManager.getPreferredMixerAttributes(attrs, device) }.getOrNull()
        if (mixer != null) {
            bitPerfectPreferred = mixer.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT
            val enc = formatAndroidPcmEncoding(mixer.format.encoding)
            val rate = mixer.format.sampleRate.takeIf { it > 0 }?.let { AudioQualityInfo.formatSampleRate(it) }
            val parts = listOfNotNull(strings.outputPreferredMixer, enc, rate, if (bitPerfectPreferred) "Bit-Perfect" else null)
            parts.joinToString(" · ").takeIf { it.isNotBlank() }
        } else null
    } else null

    val allEncodings = mutableListOf<Int>()
    val allRates = mutableListOf<Int>()
    val allChannelCounts = mutableListOf<Int>()

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        runCatching { audioManager.getSupportedMixerAttributes(device) }.getOrNull().orEmpty().forEach { mixer ->
            if (mixer.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT) {
                bitPerfectCapable = true
            }
            allEncodings += mixer.format.encoding
            if (mixer.format.sampleRate > 0) allRates += mixer.format.sampleRate
            val ch = mixer.format.channelCount
            if (ch > 0) allChannelCounts += ch
        }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        runCatching { audioManager.getDirectProfilesForAttributes(attrs) }.getOrNull().orEmpty().forEach { profile ->
            allEncodings += profile.format
            allRates += profile.sampleRates.toList()
            profile.channelMasks.forEach { mask ->
                val count = Integer.bitCount(mask)
                if (count > 0) allChannelCounts += count
            }
        }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        runCatching { device.audioProfiles }.getOrNull().orEmpty().forEach { profile ->
            allEncodings += profile.format
            allRates += profile.sampleRates.toList()
            profile.channelMasks.forEach { mask ->
                val count = Integer.bitCount(mask)
                if (count > 0) allChannelCounts += count
            }
        }
    }
    allEncodings += device.encodings.toList()
    allRates += device.sampleRates.toList()
    allChannelCounts += device.channelCounts.toList()

    val encodingArr = allEncodings.toIntArray()
    val rateArr = allRates.toIntArray()
    val channelArr = allChannelCounts.toIntArray()

    val isA2dpStub = isBluetoothA2dp && preferredMixerSummary == null &&
        isBluetoothA2dpPlaceholder(encodingArr, rateArr)

    val profileSummary = preferredMixerSummary ?: formatOutputRouteCapabilities(encodingArr, rateArr)
    val routeFormatSummary = when {
        isA2dpStub -> strings.outputBluetoothManagedBySystem
        isBluetooth && !profileSummary.isNullOrBlank() ->
            "$profileSummary (${strings.outputBluetoothHalSuffix})"
        else -> profileSummary
    }

    val spatialAudioActive = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S_V2) {
        runCatching {
            val sp = audioManager.spatializer
            sp.isAvailable && sp.isEnabled
        }.getOrDefault(false)
    } else false

    val supportedCodecsSummary = if (isA2dpStub) {
        null
    } else {
        formatSupportedHardwareCodecs(
            encodings = encodingArr,
            isBluetoothA2dp = isBluetoothA2dp,
            isBleAudio = isBleAudio,
            bluetoothA2dpNote = strings.outputBluetoothCodecsSystemNote,
        )
    }
    val hardwareCapabilitiesSummary = formatHardwareCapabilitiesSummary(
        sampleRates = if (isA2dpStub) intArrayOf() else rateArr,
        channelCounts = channelArr,
        strings = strings,
        bitPerfectCapable = bitPerfectCapable && !bitPerfectPreferred,
        spatialAudioActive = spatialAudioActive,
    )

    return ActiveOutputRouteInfo(
        deviceLabel = deviceLabel,
        routeFormatSummary = routeFormatSummary,
        supportedCodecsSummary = supportedCodecsSummary,
        hardwareCapabilitiesSummary = hardwareCapabilitiesSummary,
        bitPerfectPreferred = bitPerfectPreferred,
        isBluetoothA2dp = isBluetoothA2dp,
    )
}

internal fun formatOutputRouteCapabilities(
    encodings: IntArray,
    sampleRates: IntArray,
): String? {
    val parts = mutableListOf<String>()
    val encodingLabel = when {
        AudioFormat.ENCODING_PCM_FLOAT in encodings -> "PCM Float 32-bit"
        AudioFormat.ENCODING_PCM_32BIT in encodings -> "PCM 32-bit"
        AudioFormat.ENCODING_PCM_24BIT_PACKED in encodings -> "PCM 24-bit"
        AudioFormat.ENCODING_PCM_16BIT in encodings -> "PCM 16-bit"
        AudioFormat.ENCODING_AAC_LC in encodings -> "AAC"
        AudioFormat.ENCODING_OPUS in encodings -> "Opus"
        else -> null
    }
    if (encodingLabel != null) parts += encodingLabel
    val maxRate = sampleRates.filter { it > 0 }.maxOrNull()
    if (maxRate != null) {
        parts += AudioQualityInfo.formatSampleRate(maxRate)
    }
    return parts.joinToString(" · ").takeIf { it.isNotBlank() }
}
