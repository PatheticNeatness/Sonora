package com.sonora.music.ui

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.expressiveLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.sonora.music.core.AppSettings
import com.sonora.music.core.ChromeBarTintMode
import com.sonora.music.core.DynamicColorStyle
import com.sonora.music.core.ExpressiveSeedPalette
import com.sonora.music.core.ThemeMode
import kotlin.math.abs

@Immutable
data class ChromeBarColors(
    val container: Color,
    val content: Color,
    val secondaryContent: Color,
    val border: Color? = null,
)

val LocalChromeBarColors = compositionLocalOf<ChromeBarColors?> { null }

internal fun chromeBarColors(
    scheme: ColorScheme,
    enabled: Boolean,
    percent: Int,
): ChromeBarColors {
    val fraction = if (enabled) percent.coerceIn(0, 100) / 100f else 0f
    if (fraction <= 0f) {
        return ChromeBarColors(
            container = scheme.surfaceContainerHigh,
            content = scheme.onSurface,
            secondaryContent = scheme.onSurfaceVariant,
            border = null,
        )
    }
    val targetContainer = lerp(scheme.primaryContainer, scheme.secondaryContainer, 0.25f)
    return ChromeBarColors(
        container = lerp(scheme.surfaceContainerHigh, targetContainer, fraction),
        content = lerp(scheme.onSurface, scheme.onPrimaryContainer, fraction),
        secondaryContent = lerp(scheme.onSurfaceVariant, scheme.onPrimaryContainer.copy(alpha = 0.78f), fraction),
        border = scheme.primary.copy(alpha = 0.10f + 0.18f * fraction),
    )
}

private val SonoraDarkScheme: ColorScheme = darkColorScheme(
    primary = Color(0xFFFFB77C),
    onPrimary = Color(0xFF4D2600),
    primaryContainer = Color(0xFF6F3B00),
    onPrimaryContainer = Color(0xFFFFDCC2),
    secondary = Color(0xFFE7BD9A),
    onSecondary = Color(0xFF442B15),
    secondaryContainer = Color(0xFF5D4029),
    onSecondaryContainer = Color(0xFFFFDCC2),
    tertiary = Color(0xFFD1C58A),
    onTertiary = Color(0xFF383000),
    tertiaryContainer = Color(0xFF504700),
    onTertiaryContainer = Color(0xFFEEDF9F),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF1C1209),
    onBackground = Color(0xFFF3DFD1),
    surface = Color(0xFF1C1209),
    onSurface = Color(0xFFF3DFD1),
    surfaceVariant = Color(0xFF52443A),
    onSurfaceVariant = Color(0xFFD7C3B5),
    outline = Color(0xFFA08D80),
    outlineVariant = Color(0xFF52443A),
    inverseSurface = Color(0xFFF3DFD1),
    inverseOnSurface = Color(0xFF3A2F25),
    inversePrimary = Color(0xFF8C4F00),
    surfaceDim = Color(0xFF1C1209),
    surfaceBright = Color(0xFF44362A),
    surfaceContainerLowest = Color(0xFF160C04),
    surfaceContainerLow = Color(0xFF25190F),
    surfaceContainer = Color(0xFF291D13),
    surfaceContainerHigh = Color(0xFF34271C),
    surfaceContainerHighest = Color(0xFF403226),
)

private fun rgbToHsl(color: Color): FloatArray {
    val r = color.red
    val g = color.green
    val b = color.blue
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val l = (max + min) * 0.5f
    val d = max - min
    if (d < 1e-5f) return floatArrayOf(0f, 0f, l)
    val s = if (l > 0.5f) d / (2f - max - min) else d / (max + min)
    val h = when (max) {
        r -> ((g - b) / d + (if (g < b) 6f else 0f)) * 60f
        g -> ((b - r) / d + 2f) * 60f
        else -> ((r - g) / d + 4f) * 60f
    }
    return floatArrayOf((h % 360f + 360f) % 360f, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
}

private fun hslToColor(h: Float, s: Float, l: Float, alpha: Float = 1f): Color {
    val hue = ((h % 360f) + 360f) % 360f
    val sat = s.coerceIn(0f, 1f)
    val lit = l.coerceIn(0f, 1f)
    val c = (1f - abs(2f * lit - 1f)) * sat
    val x = c * (1f - abs((hue / 60f) % 2f - 1f))
    val m = lit - c * 0.5f
    val (r1, g1, b1) = when {
        hue < 60f -> Triple(c, x, 0f)
        hue < 120f -> Triple(x, c, 0f)
        hue < 180f -> Triple(0f, c, x)
        hue < 240f -> Triple(0f, x, c)
        hue < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color(
        red = (r1 + m).coerceIn(0f, 1f),
        green = (g1 + m).coerceIn(0f, 1f),
        blue = (b1 + m).coerceIn(0f, 1f),
        alpha = alpha,
    )
}

private fun Color.transformHsl(
    hueShiftDeg: Float = 0f,
    satScale: Float = 1f,
    maxSat: Float = 1f,
): Color {
    val hsl = rgbToHsl(this)
    return hslToColor(
        h = hsl[0] + hueShiftDeg,
        s = (hsl[1] * satScale).coerceIn(0f, maxSat),
        l = hsl[2],
        alpha = alpha,
    )
}

/**
 * Adapts a base Material 3 [ColorScheme] according to the user's Material 3 Expressive style.
 */
internal fun applyDynamicColorStyle(
    base: ColorScheme,
    dark: Boolean,
    style: DynamicColorStyle,
): ColorScheme = when (style) {
    DynamicColorStyle.TONAL -> base
    DynamicColorStyle.EXPRESSIVE -> {
        val surfaceTint = if (dark) 0.045f else 0.035f
        base.copy(
            primary = base.primary.transformHsl(satScale = 1.24f, maxSat = 0.94f),
            primaryContainer = base.primaryContainer.transformHsl(satScale = 1.20f, maxSat = 0.90f),
            secondary = base.secondary.transformHsl(hueShiftDeg = 10f, satScale = 1.16f, maxSat = 0.85f),
            secondaryContainer = base.secondaryContainer.transformHsl(hueShiftDeg = 10f, satScale = 1.18f, maxSat = 0.85f),
            tertiary = base.tertiary.transformHsl(hueShiftDeg = 28f, satScale = 1.28f, maxSat = 0.92f),
            tertiaryContainer = base.tertiaryContainer.transformHsl(hueShiftDeg = 28f, satScale = 1.24f, maxSat = 0.90f),
            surfaceContainerLow = lerp(base.surfaceContainerLow, base.primaryContainer, surfaceTint * 0.6f),
            surfaceContainer = lerp(base.surfaceContainer, base.primaryContainer, surfaceTint),
            surfaceContainerHigh = lerp(base.surfaceContainerHigh, base.primaryContainer, surfaceTint * 1.2f),
            surfaceContainerHighest = lerp(base.surfaceContainerHighest, base.primaryContainer, surfaceTint * 1.4f),
        )
    }
    DynamicColorStyle.VIBRANT -> {
        val surfaceTint = if (dark) 0.07f else 0.055f
        base.copy(
            primary = base.primary.transformHsl(satScale = 1.42f, maxSat = 1.0f),
            primaryContainer = base.primaryContainer.transformHsl(satScale = 1.38f, maxSat = 0.96f),
            secondary = base.secondary.transformHsl(satScale = 1.32f, maxSat = 0.92f),
            secondaryContainer = base.secondaryContainer.transformHsl(satScale = 1.32f, maxSat = 0.92f),
            tertiary = base.tertiary.transformHsl(hueShiftDeg = 18f, satScale = 1.38f, maxSat = 0.96f),
            tertiaryContainer = base.tertiaryContainer.transformHsl(hueShiftDeg = 18f, satScale = 1.35f, maxSat = 0.94f),
            surfaceContainerLow = lerp(base.surfaceContainerLow, base.primaryContainer, surfaceTint * 0.6f),
            surfaceContainer = lerp(base.surfaceContainer, base.primaryContainer, surfaceTint),
            surfaceContainerHigh = lerp(base.surfaceContainerHigh, base.primaryContainer, surfaceTint * 1.2f),
            surfaceContainerHighest = lerp(base.surfaceContainerHighest, base.primaryContainer, surfaceTint * 1.4f),
        )
    }
    DynamicColorStyle.MONOCHROME -> base.copy(
        primary = base.primary.transformHsl(satScale = 0.10f, maxSat = 0.08f),
        primaryContainer = base.primaryContainer.transformHsl(satScale = 0.10f, maxSat = 0.08f),
        secondary = base.secondary.transformHsl(satScale = 0.08f, maxSat = 0.06f),
        secondaryContainer = base.secondaryContainer.transformHsl(satScale = 0.08f, maxSat = 0.06f),
        tertiary = base.tertiary.transformHsl(satScale = 0.12f, maxSat = 0.10f),
        tertiaryContainer = base.tertiaryContainer.transformHsl(satScale = 0.12f, maxSat = 0.10f),
        surface = base.surface.transformHsl(satScale = 0.08f, maxSat = 0.05f),
        background = base.background.transformHsl(satScale = 0.08f, maxSat = 0.05f),
        surfaceContainerLowest = base.surfaceContainerLowest.transformHsl(satScale = 0.08f, maxSat = 0.05f),
        surfaceContainerLow = base.surfaceContainerLow.transformHsl(satScale = 0.08f, maxSat = 0.05f),
        surfaceContainer = base.surfaceContainer.transformHsl(satScale = 0.08f, maxSat = 0.05f),
        surfaceContainerHigh = base.surfaceContainerHigh.transformHsl(satScale = 0.08f, maxSat = 0.05f),
        surfaceContainerHighest = base.surfaceContainerHighest.transformHsl(satScale = 0.08f, maxSat = 0.05f),
    )
}

/**
 * Generates a full Material 3 color scheme from a user-selected [ExpressiveSeedPalette] when
 * system wallpaper dynamic color is off (or unsupported on Android < 12).
 */
internal fun buildSeedColorScheme(
    palette: ExpressiveSeedPalette,
    dark: Boolean,
    style: DynamicColorStyle,
): ColorScheme {
    val seedHsl = rgbToHsl(Color(palette.seedArgb))
    val h = seedHsl[0]
    val s = seedHsl[1].coerceIn(0.45f, 0.90f)
    val secH = (h + 14f) % 360f
    val terH = (h + 44f) % 360f
    val base = if (dark) {
        darkColorScheme(
            primary = hslToColor(h, (s * 0.92f).coerceAtMost(0.88f), 0.76f),
            onPrimary = hslToColor(h, (s * 0.95f).coerceAtMost(0.90f), 0.16f),
            primaryContainer = hslToColor(h, (s * 0.85f).coerceAtMost(0.82f), 0.28f),
            onPrimaryContainer = hslToColor(h, (s * 0.90f).coerceAtMost(0.92f), 0.90f),
            secondary = hslToColor(secH, s * 0.45f, 0.76f),
            onSecondary = hslToColor(secH, s * 0.50f, 0.18f),
            secondaryContainer = hslToColor(secH, s * 0.42f, 0.27f),
            onSecondaryContainer = hslToColor(secH, s * 0.55f, 0.90f),
            tertiary = hslToColor(terH, s * 0.65f, 0.75f),
            onTertiary = hslToColor(terH, s * 0.70f, 0.17f),
            tertiaryContainer = hslToColor(terH, s * 0.60f, 0.27f),
            onTertiaryContainer = hslToColor(terH, s * 0.70f, 0.90f),
            background = hslToColor(h, 0.18f, 0.08f),
            onBackground = hslToColor(h, 0.16f, 0.90f),
            surface = hslToColor(h, 0.18f, 0.08f),
            onSurface = hslToColor(h, 0.16f, 0.90f),
            surfaceVariant = hslToColor(h, 0.16f, 0.27f),
            onSurfaceVariant = hslToColor(h, 0.18f, 0.78f),
            outline = hslToColor(h, 0.14f, 0.56f),
            outlineVariant = hslToColor(h, 0.16f, 0.28f),
            surfaceContainerLowest = hslToColor(h, 0.20f, 0.06f),
            surfaceContainerLow = hslToColor(h, 0.18f, 0.11f),
            surfaceContainer = hslToColor(h, 0.18f, 0.13f),
            surfaceContainerHigh = hslToColor(h, 0.18f, 0.17f),
            surfaceContainerHighest = hslToColor(h, 0.18f, 0.21f),
        )
    } else {
        lightColorScheme(
            primary = hslToColor(h, (s * 0.90f).coerceAtMost(0.86f), 0.40f),
            onPrimary = Color.White,
            primaryContainer = hslToColor(h, (s * 0.85f).coerceAtMost(0.88f), 0.89f),
            onPrimaryContainer = hslToColor(h, (s * 0.90f).coerceAtMost(0.88f), 0.16f),
            secondary = hslToColor(secH, s * 0.42f, 0.41f),
            onSecondary = Color.White,
            secondaryContainer = hslToColor(secH, s * 0.46f, 0.89f),
            onSecondaryContainer = hslToColor(secH, s * 0.50f, 0.18f),
            tertiary = hslToColor(terH, s * 0.62f, 0.40f),
            onTertiary = Color.White,
            tertiaryContainer = hslToColor(terH, s * 0.65f, 0.89f),
            onTertiaryContainer = hslToColor(terH, s * 0.68f, 0.17f),
            background = hslToColor(h, 0.22f, 0.97f),
            onBackground = hslToColor(h, 0.16f, 0.12f),
            surface = hslToColor(h, 0.22f, 0.97f),
            onSurface = hslToColor(h, 0.16f, 0.12f),
            surfaceVariant = hslToColor(h, 0.18f, 0.89f),
            onSurfaceVariant = hslToColor(h, 0.16f, 0.32f),
            outline = hslToColor(h, 0.14f, 0.48f),
            outlineVariant = hslToColor(h, 0.16f, 0.80f),
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = hslToColor(h, 0.22f, 0.95f),
            surfaceContainer = hslToColor(h, 0.22f, 0.93f),
            surfaceContainerHigh = hslToColor(h, 0.22f, 0.90f),
            surfaceContainerHighest = hslToColor(h, 0.22f, 0.87f),
        )
    }
    return applyDynamicColorStyle(base, dark, style)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SonoraTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val dark = when (settings.themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val context = LocalContext.current
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = !dark
        controller.isAppearanceLightNavigationBars = !dark
    }
    val baseScheme = when {
        settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val systemDynamic = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            applyDynamicColorStyle(systemDynamic, dark, settings.dynamicColorStyle)
        }
        settings.expressiveSeedPalette == ExpressiveSeedPalette.SONORA &&
            settings.dynamicColorStyle == DynamicColorStyle.TONAL -> {
            if (dark) SonoraDarkScheme else expressiveLightColorScheme()
        }
        else -> buildSeedColorScheme(settings.expressiveSeedPalette, dark, settings.dynamicColorStyle)
    }
    val barColors = chromeBarColors(
        scheme = baseScheme,
        enabled = settings.chromeBarTintMode == ChromeBarTintMode.THEME,
        percent = settings.chromeDynamicColorPercent,
    )
    MaterialExpressiveTheme(
        colorScheme = baseScheme,
        motionScheme = MotionScheme.expressive(),
    ) {
        CompositionLocalProvider(LocalChromeBarColors provides barColors) {
            content()
        }
    }
}
