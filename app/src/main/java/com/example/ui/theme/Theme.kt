package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val UltraHdDarkColorScheme = darkColorScheme(
    primary = NeonB25,
    onPrimary = Color.Black,
    primaryContainer = SurfaceVariantDark,
    onPrimaryContainer = Color.White,
    secondary = NeonZostaje,
    onSecondary = Color.Black,
    tertiary = NeonPaton,
    onTertiary = Color.White,
    background = DarkBackground,          // Pure Pitch Obsidian (#030712)
    onBackground = TextPrimary,           // Pure Crisp White (#FFFFFF)
    surface = SurfaceDark,                // High-End Titanium Slate (#0F172A)
    onSurface = TextPrimary,              // Pure Crisp White (#FFFFFF)
    surfaceVariant = SurfaceVariantDark,   // (#162036)
    onSurfaceVariant = TextSecondary,     // Crisp Light Slate Silver (#CBD5E1)
    error = NeonError,                    // Laser Crimson (#FF1744)
    onError = Color.White,
    outline = BorderDark,                 // Precision Steel Border (#1E293B)
    outlineVariant = BorderLight          // Laser Hairline (#4D38BDF8)
)

@Composable
fun KapiTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    // Zero artificial font-scaling or density distortion for 100% native subpixel sharpness
    MaterialTheme(
        colorScheme = UltraHdDarkColorScheme,
        typography = Typography,
        content = content
    )
}
