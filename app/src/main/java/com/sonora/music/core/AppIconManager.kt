package com.sonora.music.core

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import com.sonora.music.MainActivity
import com.sonora.music.R

enum class AppIconOption(
    val label: String,
    val styleTag: String,
    val aliasSuffix: String,
    @DrawableRes val bgDrawableRes: Int,
    @DrawableRes val fgDrawableRes: Int,
) {
    DEFAULT(
        label = "Takt",
        styleTag = "Light",
        aliasSuffix = ".LauncherIconDefault",
        bgDrawableRes = R.drawable.ic_launcher_background,
        fgDrawableRes = R.drawable.ic_launcher_foreground,
    ),
    DARK(
        label = "Takt",
        styleTag = "Dark",
        aliasSuffix = ".LauncherIconDark",
        bgDrawableRes = R.drawable.ic_launcher_bg_dark,
        fgDrawableRes = R.drawable.ic_launcher_fg_takt_dark,
    ),
    VELORA(
        label = "Velora",
        styleTag = "Colorful",
        aliasSuffix = ".LauncherIconVelora",
        bgDrawableRes = R.drawable.ic_launcher_bg_velora,
        fgDrawableRes = R.drawable.ic_launcher_fg_velora,
    ),
    ;

    companion object {
        fun fromStoredName(raw: String?): AppIconOption = when (raw?.trim()?.uppercase()) {
            "DARK", "DARK_PRISM", "SOLO_DARK", "WAVE_DARK" -> DARK
            "VELORA", "AURORA", "WAVE_COLOR" -> VELORA
            else -> DEFAULT
        }
    }
}

object AppIconManager {
    internal val componentNamespace: String
        get() = MainActivity::class.java.name.substringBeforeLast('.')

    internal fun aliasComponentName(packageName: String, option: AppIconOption): ComponentName =
        ComponentName(packageName, componentNamespace + option.aliasSuffix)

    fun apply(context: Context, selected: AppIconOption) {
        val pm = context.packageManager
        val pkg = context.packageName
        // Enable the target alias first so there is never a moment with zero launcher icons.
        pm.setComponentEnabledSetting(
            aliasComponentName(pkg, selected),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP,
        )
        for (option in AppIconOption.entries) {
            if (option == selected) continue
            pm.setComponentEnabledSetting(
                aliasComponentName(pkg, option),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP,
            )
        }
    }
}
