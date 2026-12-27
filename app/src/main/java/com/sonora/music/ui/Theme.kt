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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.sonora.music.core.AppSettings
import com.sonora.music.core.ThemeMode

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
    val scheme = when {
        settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        dark -> SonoraDarkScheme
        else -> expressiveLightColorScheme()
    }
    MaterialExpressiveTheme(
        colorScheme = scheme,
        motionScheme = MotionScheme.expressive(),
        content = content,
    )
}
