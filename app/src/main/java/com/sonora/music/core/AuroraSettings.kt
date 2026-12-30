package com.sonora.music.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Profiles describe the sound of the headphones to compensate for, not measured device curves. */
@Serializable
enum class HeadphoneSignature { NEUTRAL, BASS_HEAVY, BASS_LIGHT, BRIGHT, RECESSED_MIDS }

@Serializable
data class AuroraBand(val hz: Int, val db: Int = 0, val qTenths: Int = 10) {
    fun normalized() = AuroraBand(hz.coerceIn(30, 18000), db.coerceIn(-9, 9), qTenths.coerceIn(3, 60))
}

val auroraCenters = listOf(31, 63, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)
private val defaultBands = listOf(90, 350, 2400, 8500).map { AuroraBand(it) }

@Serializable
data class AuroraTuning(
    val intensity: Int = 55,
    val bass: Int = 60,
    val presence: Int = 55,
    val width: Int = 55,
    val transients: Int = 45,
    val detail: Int = 40,
    val noise: Int = 35,
    val preserveVolume: Boolean = true,
    val lowVolumeCompensation: Boolean = true,
    val headphones: HeadphoneSignature = HeadphoneSignature.NEUTRAL,
    val parametric: Boolean = false,
    val graphic: List<Int> = List(10) { 0 },
    val bands: List<AuroraBand> = defaultBands,
    val balance: Int = 0,
    val autoPreamp: Boolean = true,
) {
    val hasEqOrCorrection: Boolean
        get() = headphones != HeadphoneSignature.NEUTRAL ||
            balance != 0 ||
            if (parametric) bands.any { it.db != 0 } else graphic.any { it != 0 }

    val hasAnyEffect: Boolean
        get() = intensity > 0 || noise > 0 || hasEqOrCorrection

    fun normalized() = copy(
        intensity = intensity.coerceIn(0, 100),
        bass = bass.coerceIn(0, 100),
        presence = presence.coerceIn(0, 100),
        width = width.coerceIn(0, 100),
        transients = transients.coerceIn(0, 100),
        detail = detail.coerceIn(0, 100),
        noise = noise.coerceIn(0, 100),
        balance = balance.coerceIn(-100, 100),
        graphic = auroraCenters.indices.map { (graphic.getOrNull(it) ?: 0).coerceIn(-9, 9) },
        bands = defaultBands.mapIndexed { i, band -> (bands.getOrNull(i) ?: band).normalized() },
    )
}

@Serializable
data class AuroraProfile(val name: String, val tuning: AuroraTuning)

@Serializable
data class AuroraSettings(
    val enabled: Boolean = false,
    val tuning: AuroraTuning = AuroraTuning(),
    val profiles: List<AuroraProfile> = emptyList(),
) {
    fun normalized() = copy(
        tuning = tuning.normalized(),
        profiles = profiles.take(MAX_PROFILES).map {
            AuroraProfile(it.name.trim().take(32), it.tuning.normalized())
        }.filter { it.name.isNotEmpty() }.distinctBy { it.name },
    )

    fun saveProfile(name: String): AuroraSettings {
        val label = name.trim().take(32)
        if (label.isEmpty()) return this
        val others = profiles.filterNot { it.name == label }
        if (others.size >= MAX_PROFILES) return this
        return copy(profiles = others + AuroraProfile(label, tuning.normalized()))
    }

    fun encode(): String = json.encodeToString(this)

    companion object {
        const val MAX_PROFILES = 12
        private val json = Json { ignoreUnknownKeys = true }
        fun decode(raw: String?): AuroraSettings = raw?.let {
            runCatching { json.decodeFromString<AuroraSettings>(it).normalized() }.getOrNull()
        } ?: AuroraSettings()
    }
}
