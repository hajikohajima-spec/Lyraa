package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Shared dark / light neutrals
val AmoledBlack = Color(0xFF000000)
val AmoledSurfaceLow = Color(0xFF08080C)
val AmoledSurface = Color(0xFF101017)
val AmoledSurfaceHigh = Color(0xFF181822)
val AmoledSurfaceHighest = Color(0xFF222230)

val ObsidianBg = Color(0xFF0C0C14)
val ObsidianSurfaceLow = Color(0xFF13131F)
val ObsidianSurface = Color(0xFF191928)
val ObsidianSurfaceHigh = Color(0xFF222234)
val ObsidianSurfaceHighest = Color(0xFF2C2C42)

val LightBg = Color(0xFFF7F7FB)
val LightSurfaceLow = Color(0xFFFFFFFF)
val LightSurface = Color(0xFFF0F0F7)
val LightSurfaceHigh = Color(0xFFE7E7F1)
val LightSurfaceHighest = Color(0xFFDCDCE9)

val LightOnSurface = Color(0xFF14141F)
val LightOnSurfaceVariant = Color(0xFF56566B)
val DarkOnSurface = Color(0xFFF3F3FA)
val DarkOnSurfaceVariant = Color(0xFFA0A0B8)

// Accent Palettes
enum class AccentPalette(
    val displayName: String,
    val darkPrimary: Color,
    val darkOnPrimary: Color,
    val darkPrimaryContainer: Color,
    val darkOnPrimaryContainer: Color,
    val darkSecondary: Color,
    val lightPrimary: Color,
    val lightOnPrimary: Color,
    val lightPrimaryContainer: Color,
    val lightOnPrimaryContainer: Color,
    val lightSecondary: Color,
) {
    VIOLET(
        displayName = "Violet Pulse",
        darkPrimary = Color(0xFFB39DFF),
        darkOnPrimary = Color(0xFF1F0A5E),
        darkPrimaryContainer = Color(0xFF332070),
        darkOnPrimaryContainer = Color(0xFFE7DDFF),
        darkSecondary = Color(0xFF38E1F2),
        lightPrimary = Color(0xFF6246EA),
        lightOnPrimary = Color(0xFFFFFFFF),
        lightPrimaryContainer = Color(0xFFE8E2FF),
        lightOnPrimaryContainer = Color(0xFF220E6B),
        lightSecondary = Color(0xFF0891B2),
    ),
    CYAN(
        displayName = "Electric Cyan",
        darkPrimary = Color(0xFF38E1F2),
        darkOnPrimary = Color(0xFF00363D),
        darkPrimaryContainer = Color(0xFF004F58),
        darkOnPrimaryContainer = Color(0xFFB0F4FC),
        darkSecondary = Color(0xFFA78BFA),
        lightPrimary = Color(0xFF007A8C),
        lightOnPrimary = Color(0xFFFFFFFF),
        lightPrimaryContainer = Color(0xFFCFF7FC),
        lightOnPrimaryContainer = Color(0xFF002026),
        lightSecondary = Color(0xFF6246EA),
    ),
    CORAL(
        displayName = "Coral Flame",
        darkPrimary = Color(0xFFFF8599),
        darkOnPrimary = Color(0xFF56071F),
        darkPrimaryContainer = Color(0xFF7B1934),
        darkOnPrimaryContainer = Color(0xFFFFD9DF),
        darkSecondary = Color(0xFFFBBF24),
        lightPrimary = Color(0xFFD9365A),
        lightOnPrimary = Color(0xFFFFFFFF),
        lightPrimaryContainer = Color(0xFFFFE0E6),
        lightOnPrimaryContainer = Color(0xFF470316),
        lightSecondary = Color(0xFFD97706),
    ),
    MINT(
        displayName = "Mint Aura",
        darkPrimary = Color(0xFF4CE5A9),
        darkOnPrimary = Color(0xFF003824),
        darkPrimaryContainer = Color(0xFF005236),
        darkOnPrimaryContainer = Color(0xFFBEFADE),
        darkSecondary = Color(0xFF5BC8FA),
        lightPrimary = Color(0xFF058A5E),
        lightOnPrimary = Color(0xFFFFFFFF),
        lightPrimaryContainer = Color(0xFFCFFAE8),
        lightOnPrimaryContainer = Color(0xFF002114),
        lightSecondary = Color(0xFF0284C7),
    ),
}

// Status colors
val SyncGreen = Color(0xFF34D399)
val OfflineAmber = Color(0xFFFBBF24)
val ErrorRose = Color(0xFFFB7185)
