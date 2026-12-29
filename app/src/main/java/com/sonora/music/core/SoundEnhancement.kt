package com.sonora.music.core

enum class SoundEnhancementPreset {
    CLARITY,
    VOCALS,
    BASS_BOOST,
    OLD_RECORDINGS,
}

/** On-device tone shaping and cleanup. Disabled by default so untouched playback stays bit-exact. */
data class SoundEnhancementSettings(
    val enabled: Boolean = false,
    /** Adaptive high-frequency harmonic restoration and gentle stereo widening (DSEE / Sound Enhancer style). */
    val detailRestoration: Boolean = false,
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
    val hasActiveProcessing: Boolean
        get() = detailRestoration || (enabled && strengthPercent > 0)
}
