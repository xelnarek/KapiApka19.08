package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

private val MatteCharcoalColorScheme = darkColorScheme(
    primary = NeonB10,
    onPrimary = Color.White,
    primaryContainer = SurfaceVariantDark,
    onPrimaryContainer = Color.White,
    secondary = NeonB25,
    onSecondary = Color.White,
    tertiary = NeonZostaje,               // Green for success/positive
    onTertiary = Color.White,
    background = DarkBackground,          // Deep Matte Charcoal (#0C0E12)
    onBackground = TextPrimary,           // Pure Crisp White (#F1F5F9)
    surface = SurfaceDark,                // Matte Grey Surface (#181C24)
    onSurface = TextPrimary,              // Pure Crisp White (#F1F5F9)
    surfaceVariant = SurfaceVariantDark,   // (#1E232E)
    onSurfaceVariant = TextSecondary,     // Muted Slate Gray (#94A3B8)
    error = NeonError,                    // Crimson Rose (#EF4444)
    onError = Color.White,
    outline = BorderDark,                 // Matte Steel Border (#28303E)
    outlineVariant = BorderLight
)

@Composable
fun KapiTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val configuration = LocalConfiguration.current
    val screenWidthDp = configuration.screenWidthDp
    
    // Dynamic adaptive layout scaling (preserving native pixel density for 100% crispness)
    val scaleFactor = (screenWidthDp / 390f).coerceIn(0.92f, 1.15f)
    val currentDensity = LocalDensity.current
    val dynamicDensity = Density(
        density = currentDensity.density,
        fontScale = (currentDensity.fontScale * scaleFactor).coerceIn(0.85f, 1.25f)
    )

    androidx.compose.runtime.CompositionLocalProvider(
        LocalDensity provides dynamicDensity
    ) {
        MaterialTheme(
            colorScheme = MatteCharcoalColorScheme,
            typography = Typography,
            content = content
        )
    }
}

