package com.sonora.music.core

import kotlinx.serialization.Serializable

@Serializable
enum class EnhancementMode(val full: Boolean, val restore: Boolean) {
    OFF(false, false),
    FULL(true, false),
    DETAIL(false, true),
    COMBINED(true, true),
    ;

    companion object {
        fun fromLegacy(enabled: Boolean) = if (enabled) COMBINED else OFF
    }
}

@Serializable
data class AdaptiveSound(
    val mode: EnhancementMode = EnhancementMode.OFF,
    val intensity: Int = 55,
    val preserveVolume: Boolean = true,
    val reduceNoise: Boolean = false,
    val fullness: Int = 50,
    val width: Int = 50,
    val detail: Int = 50,
    val presence: Int = 50,
    val noiseReduction: Int = 50,
) {
    val active: Boolean get() = mode != EnhancementMode.OFF && intensity > 0

    fun normalized() = copy(
        intensity = intensity.coerceIn(0, 100),
        fullness = fullness.coerceIn(0, 100),
        width = width.coerceIn(0, 100),
        detail = detail.coerceIn(0, 100),
        presence = presence.coerceIn(0, 100),
        noiseReduction = noiseReduction.coerceIn(0, 100),
    )
}

/** Default adaptive sound preset for fresh installs and reset actions. */
val DEFAULT_ADAPTIVE_SOUND = AdaptiveSound(
    mode = EnhancementMode.DETAIL,
    intensity = 85,
    preserveVolume = false,
    reduceNoise = true,
)

internal fun initialAdaptiveSound(emptyPreferences: Boolean, firstInstall: Long, lastUpdate: Long) =
    if (emptyPreferences && firstInstall > 0 && firstInstall == lastUpdate) DEFAULT_ADAPTIVE_SOUND
    else AdaptiveSound()

enum class SoundEnhancementPreset {
    CLARITY,
    VOCALS,
    BASS_BOOST,
    OLD_RECORDINGS,
}

/** On-device tone shaping and cleanup. Disabled by default so untouched playback stays bit-exact. */
data class SoundEnhancementSettings(
    val enabled: Boolean = false,
    val adaptive: AdaptiveSound = AdaptiveSound(),
    val preset: SoundEnhancementPreset = SoundEnhancementPreset.CLARITY,
    /** Low-shelf adjustment, -100..100. */
    val bassBoostPercent: Int = 0,
    /** Presence adjustment, -100..100. */
    val clarityPercent: Int = 0,
    val strengthPercent: Int = 100,
    val rumbleCut: Boolean = true,
    val airLift: Boolean = true,
    val hissReduction: Boolean = false,
    // Momentary comparison is deliberately never restored across launches.
    val compareDry: Boolean = false,
) {
    val eqActive: Boolean get() = enabled && strengthPercent > 0
    val hasActiveProcessing: Boolean get() = adaptive.active || eqActive
}
