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
    val preset: SoundEnhancementPreset = SoundEnhancementPreset.CLARITY,
    /** Extra low-shelf boost on top of the selected preset, 0..100. */
    val bassBoostPercent: Int = 0,
    /** Extra presence boost on top of the selected preset, 0..100. */
    val clarityPercent: Int = 0,
)
