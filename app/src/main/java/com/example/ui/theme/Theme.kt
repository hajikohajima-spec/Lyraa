package com.example.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

enum class ThemeMode(val displayName: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
}

val LyraShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

private fun buildDarkScheme(accent: AccentPalette, amoledBlack: Boolean): ColorScheme =
    darkColorScheme(
        primary = accent.darkPrimary,
        onPrimary = accent.darkOnPrimary,
        primaryContainer = accent.darkPrimaryContainer,
        onPrimaryContainer = accent.darkOnPrimaryContainer,
        secondary = accent.darkSecondary,
        onSecondary = Color(0xFF002026),
        secondaryContainer = if (amoledBlack) AmoledSurfaceHigh else ObsidianSurfaceHigh,
        onSecondaryContainer = DarkOnSurface,
        tertiary = SyncGreen,
        background = if (amoledBlack) AmoledBlack else ObsidianBg,
        onBackground = DarkOnSurface,
        surface = if (amoledBlack) AmoledBlack else ObsidianBg,
        onSurface = DarkOnSurface,
        surfaceVariant = if (amoledBlack) AmoledSurfaceHigh else ObsidianSurfaceHigh,
        onSurfaceVariant = DarkOnSurfaceVariant,
        surfaceContainerLowest = if (amoledBlack) AmoledBlack else ObsidianBg,
        surfaceContainerLow = if (amoledBlack) AmoledSurfaceLow else ObsidianSurfaceLow,
        surfaceContainer = if (amoledBlack) AmoledSurface else ObsidianSurface,
        surfaceContainerHigh = if (amoledBlack) AmoledSurfaceHigh else ObsidianSurfaceHigh,
        surfaceContainerHighest = if (amoledBlack) AmoledSurfaceHighest else ObsidianSurfaceHighest,
        outline = Color(0xFF3A3A50),
        outlineVariant = Color(0xFF232333),
        error = ErrorRose,
        onError = Color(0xFF470316),
    )

private fun buildLightScheme(accent: AccentPalette): ColorScheme =
    lightColorScheme(
        primary = accent.lightPrimary,
        onPrimary = accent.lightOnPrimary,
        primaryContainer = accent.lightPrimaryContainer,
        onPrimaryContainer = accent.lightOnPrimaryContainer,
        secondary = accent.lightSecondary,
        onSecondary = Color.White,
        secondaryContainer = LightSurfaceHigh,
        onSecondaryContainer = LightOnSurface,
        tertiary = Color(0xFF059669),
        background = LightBg,
        onBackground = LightOnSurface,
        surface = LightBg,
        onSurface = LightOnSurface,
        surfaceVariant = LightSurfaceHigh,
        onSurfaceVariant = LightOnSurfaceVariant,
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = LightSurfaceLow,
        surfaceContainer = LightSurface,
        surfaceContainerHigh = LightSurfaceHigh,
        surfaceContainerHighest = LightSurfaceHighest,
        outline = Color(0xFFC2C2D6),
        outlineVariant = Color(0xFFE0E0EC),
        error = Color(0xFFDC2626),
        onError = Color.White,
    )

@Composable
fun LyraTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    amoledBlack: Boolean = false,
    dynamicColor: Boolean = true,
    accentPalette: AccentPalette = AccentPalette.VIOLET,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val context = LocalContext.current
    val baseScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        useDark -> buildDarkScheme(accentPalette, amoledBlack)
        else -> buildLightScheme(accentPalette)
    }

    val colorScheme = if (useDark && amoledBlack) {
        baseScheme.copy(
            background = AmoledBlack,
            surface = AmoledBlack,
            surfaceContainerLowest = AmoledBlack,
            surfaceContainerLow = AmoledSurfaceLow,
            surfaceContainer = AmoledSurface,
            surfaceContainerHigh = AmoledSurfaceHigh,
            surfaceContainerHighest = AmoledSurfaceHighest,
            outlineVariant = Color(0xFF1D1D29),
        )
    } else {
        baseScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !useDark
                    isAppearanceLightNavigationBars = !useDark
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = LyraShapes,
        content = content,
    )
}
