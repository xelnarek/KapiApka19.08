package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// ============================================================================
// Ultra-HD Obsidian Glass & Precision Telemetry Palette
// OLED Abyss Black (#05070B), Machined Anodized Slate (#111622),
// Luminous Glacier Cyan (#38BDF8), Laser Emerald (#34D399), HDR Amber (#FBBF24)
// ============================================================================

// Backgrounds & Surface Depths (True OLED Contrast + Multi-Tier Obsidian Glass)
val DarkBackground = Color(0xFF05070B)          // True OLED Abyss Black Canvas
val DarkBackgroundElevated = Color(0xFF0B0F17)  // Obsidian Cockpit Base Panel
val SurfaceDark = Color(0xFF111622)             // Machined Anodized Slate Surface
val SurfaceGlass = Color(0xEB111622)            // Translucent Obsidian Glass Surface
val SurfaceVariantDark = Color(0xFF182030)      // Elevated Precision Titanium Container
val SurfaceCardHighlight = Color(0xFF212B40)    // Active Specular Glass Surface
val SurfaceInput = Color(0xFF070A10)            // Recessed Carbon Input Chamber

// Precision Hairline & Specular Bevel Borders
val BorderDark = Color(0xFF242E42)              // Crisp Titanium Structural Hairline
val BorderLight = Color(0x3DFFFFFF)             // Refined Specular White Hairline
val BorderGlow = Color(0x9938BDF8)              // Luminous Glacier Cyan Focus Rim
val BorderSpecular = Color(0x66E2E8F0)          // Razor Top Specular Edge Highlight
val BorderAmber = Color(0x8CFBBF24)             // HDR Amber Rim
val BorderGreen = Color(0x8C34D399)             // Laser Emerald Rim
val BorderPurple = Color(0x8CA78BFA)            // Amethyst Violet Rim

// Typography Colors (Ultra-Crisp Subpixel Readability on OLED Black)
val TextPrimary = Color(0xFFF8FAFC)             // Pure Optical White
val TextSecondary = Color(0xFFCBD5E1)           // High-Readability Platinum Silver
val TextMuted = Color(0xFF8B99B0)               // Clean Cool Titanium Muted
val TextAccent = Color(0xFF38BDF8)              // Luminous Cyan Accent

// Luminous Precision Sector & Operational Accents
val NeonB25 = Color(0xFF38BDF8)                 // Luminous Glacier Cyan (Primary Optical Accent)
val SectorB25 = Color(0xFF7DD3FC)               // Ice Sky Platinum
val NeonB10 = Color(0xFF60A5FA)                 // Precision Sapphire Blue (B10)
val NeonPaton = Color(0xFFA78BFA)               // Luminous Amethyst Violet (PATON)
val NeonWc = Color(0xFFFBBF24)                  // HDR Signal Amber Gold (WC / Oczekiwanie)
val NeonZostaje = Color(0xFF34D399)             // Ultra-Crisp Laser Emerald (ZOSTAJE / Success OK)
val NeonError = Color(0xFFF43F5E)               // Precision Rose Crimson (Error / Alert)
val NeonIssued = Color(0xFF818CF8)              // Electric Indigo (Wydana)
val StatusWarning = Color(0xFFF59E0B)           // Warm Warning Amber
val ZoneViolet = Color(0xFFC084FC)              // Container Alley / Floor Zone Badge
val AdrAmber = Color(0xFFFB923C)                // Hazmat / ADR High-Vis Warning
val GlobalAmberGold = Color(0xFFFFD147)         // KapiKluska Global Active Tab Amber Gold
val GlobalAmberBright = Color(0xFFFFE58F)       // KapiKluska Global Specular Amber Rim

// Authentic Courier Brand Accents
val CarrierDhlYellow = Color(0xFFFACC15)        // DHL Canary Yellow
val CarrierDhlRed = Color(0xFFEF4444)           // DHL Express Red
val CarrierFedExPurple = Color(0xFFA855F7)      // FedEx Royal Purple
val CarrierFedExOrange = Color(0xFFFB923C)      // FedEx Orange

// Crisp Multi-Stop Surface Gradients & Specular Rim Brushes
val CardGradientDark = Brush.verticalGradient(
    colors = listOf(SurfaceVariantDark.copy(alpha = 0.78f), SurfaceDark, DarkBackgroundElevated)
)

val SurfaceGradientCard = Brush.linearGradient(
    colors = listOf(SurfaceVariantDark.copy(alpha = 0.52f), SurfaceDark, DarkBackgroundElevated)
)

val GlowGradientCyan = Brush.linearGradient(
    colors = listOf(NeonB25.copy(alpha = 0.22f), Color.Transparent)
)

val GlowGradientGreen = Brush.linearGradient(
    colors = listOf(NeonZostaje.copy(alpha = 0.24f), Color.Transparent)
)

val GlowGradientAmber = Brush.linearGradient(
    colors = listOf(NeonWc.copy(alpha = 0.24f), Color.Transparent)
)

val GlowGradientViolet = Brush.linearGradient(
    colors = listOf(NeonPaton.copy(alpha = 0.24f), Color.Transparent)
)

val HeaderGradient = Brush.verticalGradient(
    colors = listOf(Color(0xFF101726), DarkBackgroundElevated, DarkBackground)
)

val SpecularBorderBrush = Brush.verticalGradient(
    colors = listOf(
        Color(0x52FFFFFF),
        Color(0x1CFFFFFF),
        BorderDark
    )
)
