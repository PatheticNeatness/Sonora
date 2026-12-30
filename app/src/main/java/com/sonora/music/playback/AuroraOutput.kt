package com.sonora.music.playback

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import com.sonora.music.core.HeadphoneSignature
import com.sonora.music.core.SoundEnhancementSettings
import kotlinx.coroutines.flow.MutableStateFlow

internal data class AuroraOutput(val type: Int, val name: String, val correction: HeadphoneSignature?) {
    val key get() = "$type/$name"
}

internal fun SoundEnhancementSettings.forOutput(output: AuroraOutput?): SoundEnhancementSettings {
    val correction = output?.correction ?: return this
    if (!aurora.enabled || !aurora.tuning.isV2) return this
    return copy(aurora = aurora.copy(tuning = aurora.tuning.copy(headphones = correction)))
}

/** Keep device labels out of exported tuning profiles. Never guess from connected but idle devices. */
internal class AuroraRoutes(private val context: Context) {
    private val saved by lazy { context.getSharedPreferences("aurora_outputs", Context.MODE_PRIVATE) }
    private val attributes by lazy {
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    }
    val route = MutableStateFlow<AuroraOutput?>(null)

    fun refresh() {
        route.value = runCatching { current() }.getOrNull()
    }

    private fun current(): AuroraOutput? {
        if (Build.VERSION.SDK_INT < 33) return null
        val device = context.getSystemService(AudioManager::class.java)
            ?.getAudioDevicesForAttributes(attributes)?.singleOrNull() ?: return null
        when (device.type) {
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET -> Unit
            else -> return null
        }
        val name = device.productName.toString().trim().ifEmpty { return null }
        val output = AuroraOutput(device.type, name, null)
        val signature = saved.getString(output.key, null)
        return output.copy(correction = HeadphoneSignature.entries.find { it.name == signature })
    }

    fun bind(output: AuroraOutput, correction: HeadphoneSignature?) {
        if (route.value != output) return
        saved.edit().putString(output.key, correction?.name).apply()
        route.value = output.copy(correction = correction)
    }
}
