package com.sonora.music.core

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import com.sonora.music.R

enum class AppIconOption(
    val label: String,
    val styleTag: String,
    val aliasSuffix: String,
    @DrawableRes val bgDrawableRes: Int,
    @DrawableRes val fgDrawableRes: Int,
) {
    DEFAULT(
        label = "Classic",
        styleTag = "Light",
        aliasSuffix = ".LauncherIconDefault",
        bgDrawableRes = R.drawable.ic_launcher_background,
        fgDrawableRes = R.drawable.ic_launcher_foreground,
    ),
    DARK_PRISM(
        label = "Prism",
        styleTag = "Dark",
        aliasSuffix = ".LauncherIconDarkPrism",
        bgDrawableRes = R.drawable.ic_launcher_bg_dark,
        fgDrawableRes = R.drawable.ic_launcher_foreground,
    ),
    AURORA(
        label = "Aurora",
        styleTag = "Colorful",
        aliasSuffix = ".LauncherIconAurora",
        bgDrawableRes = R.drawable.ic_launcher_bg_aurora,
        fgDrawableRes = R.drawable.ic_launcher_fg_arch_white,
    ),
    SOLO_LIGHT(
        label = "Solo",
        styleTag = "Light",
        aliasSuffix = ".LauncherIconSoloLight",
        bgDrawableRes = R.drawable.ic_launcher_background,
        fgDrawableRes = R.drawable.ic_launcher_fg_solo_prism,
    ),
    SOLO_DARK(
        label = "Sunset",
        styleTag = "Dark",
        aliasSuffix = ".LauncherIconSoloDark",
        bgDrawableRes = R.drawable.ic_launcher_bg_dark,
        fgDrawableRes = R.drawable.ic_launcher_fg_solo_sunset,
    ),
    WAVE_COLOR(
        label = "Wave",
        styleTag = "Colorful",
        aliasSuffix = ".LauncherIconWaveColor",
        bgDrawableRes = R.drawable.ic_launcher_bg_indigo,
        fgDrawableRes = R.drawable.ic_launcher_fg_wave_white,
    ),
    WAVE_DARK(
        label = "Pulse",
        styleTag = "Dark",
        aliasSuffix = ".LauncherIconWaveDark",
        bgDrawableRes = R.drawable.ic_launcher_bg_oled,
        fgDrawableRes = R.drawable.ic_launcher_fg_wave_neon,
    ),
}

object AppIconManager {
    fun apply(context: Context, selected: AppIconOption) {
        val pm = context.packageManager
        val pkg = context.packageName
        // Enable the target alias first so there is never a moment with zero launcher icons.
        pm.setComponentEnabledSetting(
            ComponentName(pkg, pkg + selected.aliasSuffix),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP,
        )
        for (option in AppIconOption.entries) {
            if (option == selected) continue
            pm.setComponentEnabledSetting(
                ComponentName(pkg, pkg + option.aliasSuffix),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP,
            )
        }
    }
}
