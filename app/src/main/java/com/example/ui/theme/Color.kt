package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// ============================================================================
// Precision Industrial Obsidian Pro Palette (Crisp High-Contrast Enterprise UI)
// ============================================================================

// Backgrounds & Surface Depths (Rich Obsidian & Elevated Slate Tiers)
val DarkBackground = Color(0xFF070B12)          // Deep Obsidian Midnight Canvas
val DarkBackgroundElevated = Color(0xFF0D1321)  // Cockpit Slate Base Panel
val SurfaceDark = Color(0xFF121A2B)             // Crisp Dark Titanium Slate Surface
val SurfaceGlass = Color(0xEC121A2B)            // Frosted Translucent HUD Surface
val SurfaceVariantDark = Color(0xFF19243A)       // Elevated Interactive Container
val SurfaceCardHighlight = Color(0xFF22304C)     // Active / Highlight Slate Surface
val SurfaceInput = Color(0xFF090E18)            // Recessed Input Chamber

// Precision Hairline & Structural Borders (Zero Muddy Glow Halos)
val BorderDark = Color(0xFF222F46)              // Crisp Structural Hairline Border
val BorderLight = Color(0x5238BDF8)             // Refined Sky Accent Hairline
val BorderGlow = Color(0x8838BDF8)              // High-Contrast Active Focus Rim
val BorderSpecular = Color(0x28FFFFFF)          // Subtle Top Specular Edge Highlight
val BorderAmber = Color(0x7AFBBF24)             // Refined Amber Rim
val BorderGreen = Color(0x7A34D399)             // Refined Emerald Rim
val BorderPurple = Color(0x7AA78BFA)            // Refined Violet Rim

// Typography Colors (Subpixel Crispness Without OLED Halation Blur)
val TextPrimary = Color(0xFFF8FAFC)            // Crisp Alabaster White
val TextSecondary = Color(0xFFCBD5E1)          // High-Readability Slate Silver
val TextMuted = Color(0xFF7C8EA8)              // Clean Secondary Metadata Slate
val TextAccent = Color(0xFF38BDF8)             // Precision Electric Sky

// Calibrated Sector & Operational Accents (Balanced Enterprise Luminance)
val NeonPaton = Color(0xFFA78BFA)               // Royal Violet (PATON)
val NeonB25 = Color(0xFF38BDF8)                 // Electric Sky Cyan (B25 / Primary Accent)
val NeonB10 = Color(0xFF60A5FA)                 // Precision Cobalt Blue (B10)
val NeonWc = Color(0xFFFBBF24)                  // Industrial Amber Gold (WC / Oczekiwanie)
val NeonZostaje = Color(0xFF34D399)             // Crisp Emerald Mint (ZOSTAJE / Success)
val NeonError = Color(0xFFF43F5E)               // Precision Rose Crimson (Error / Admin)
val NeonIssued = Color(0xFF818CF8)              // Soft Indigo (Wydana)
val StatusWarning = Color(0xFFF59E0B)           // Warm Warning Amber

// Authentic Courier Brand Accents
val CarrierDhlYellow = Color(0xFFFACC15)        // DHL Canary Yellow
val CarrierDhlRed = Color(0xFFEF4444)           // DHL Express Red
val CarrierFedExPurple = Color(0xFFA855F7)      // FedEx Royal Purple
val CarrierFedExOrange = Color(0xFFFB923C)      // FedEx Orange

// Crisp Surface Gradients & Specular Rim Brushes
val CardGradientDark = Brush.verticalGradient(
    colors = listOf(SurfaceVariantDark.copy(alpha = 0.72f), SurfaceDark)
)

val SurfaceGradientCard = Brush.linearGradient(
    colors = listOf(SurfaceDark, DarkBackgroundElevated)
)

val GlowGradientCyan = Brush.linearGradient(
    colors = listOf(NeonB25.copy(alpha = 0.22f), Color.Transparent)
)

val GlowGradientGreen = Brush.linearGradient(
    colors = listOf(NeonZostaje.copy(alpha = 0.22f), Color.Transparent)
)

val GlowGradientAmber = Brush.linearGradient(
    colors = listOf(NeonWc.copy(alpha = 0.22f), Color.Transparent)
)

val GlowGradientViolet = Brush.linearGradient(
    colors = listOf(NeonPaton.copy(alpha = 0.22f), Color.Transparent)
)

val HeaderGradient = Brush.verticalGradient(
    colors = listOf(DarkBackgroundElevated, DarkBackground)
)

val SpecularBorderBrush = Brush.verticalGradient(
    colors = listOf(
        Color(0x38FFFFFF),
        BorderDark
    )
)
