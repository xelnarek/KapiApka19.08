package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// ============================================================================
// Stealth Graphite, Pure Black & Diamond White Pro Palette
// High-End Industrial Minimalist UI (Linear / Apple Pro / Aerospace Grade)
// Dominant: Pitch Black (#0A0C10), Matte Graphite (#181B22), Diamond White (#FFFFFF)
// Precision Accents (10%): Signal Emerald, Signal Crimson, Signal Amber, Violet
// ============================================================================

// Backgrounds & Surface Depths (Neutral Pitch Black & Tiered Charcoal Graphite)
val DarkBackground = Color(0xFF0A0C10)          // Deepest Onyx / Pitch Black Canvas (OLED battery saver)
val DarkBackgroundElevated = Color(0xFF12141A)  // Cockpit Stealth Graphite Base Panel
val SurfaceDark = Color(0xFF181B22)             // Crisp Matte Graphite Surface (Clean, zero muddy blue)
val SurfaceGlass = Color(0xF2181B22)            // Frosted Translucent Graphite Surface
val SurfaceVariantDark = Color(0xFF20242D)       // Elevated Charcoal Graphite Container
val SurfaceCardHighlight = Color(0xFF282D39)     // Active / Highlighted Graphite Surface
val SurfaceInput = Color(0xFF0D0F14)            // Recessed Deep Jet Black Chamber

// Precision Hairline & Structural Borders (Razor-Sharp Graphite & Specular White)
val BorderDark = Color(0xFF282C38)              // Crisp Structural Hairline Graphite Border
val BorderLight = Color(0x38FFFFFF)             // Refined Specular White Hairline
val BorderGlow = Color(0x75FFFFFF)              // High-Contrast Pure Diamond White Focus Rim
val BorderSpecular = Color(0x45FFFFFF)          // Sharp Top Specular Edge Highlight
val BorderAmber = Color(0x80F59E0B)             // Signal Amber Rim
val BorderGreen = Color(0x8010B981)             // Signal Emerald Rim
val BorderPurple = Color(0x808B5CF6)            // Signal Violet Rim

// Typography Colors (Extreme Contrast & Crisp Subpixel Readability)
val TextPrimary = Color(0xFFFFFFFF)            // Pure Diamond White (100% Crisp)
val TextSecondary = Color(0xFFCBD5E1)          // High-Readability Slate Platinum Silver
val TextMuted = Color(0xFF8692A6)              // Clean Industrial Cool Graphite
val TextAccent = Color(0xFFFFFFFF)             // High-Contrast Pure White Accent

// Primary Action Accent (Crisp Diamond White / Platinum for Buttons & Highlights)
// Replaces excessive cyan with sleek, high-end monochrome white on graphite!
val NeonB25 = Color(0xFFF1F5F9)                 // Crisp Luminous Platinum White (Primary Button / Accent)
val SectorB25 = Color(0xFFE2E8F0)               // Sector B25 Platinum White
val NeonB10 = Color(0xFF3B82F6)                 // Precision Cobalt Blue (B10)
val NeonPaton = Color(0xFF8B5CF6)               // Royal Violet (PATON)
val NeonWc = Color(0xFFF59E0B)                  // Industrial Signal Amber (WC / Oczekiwanie)
val NeonZostaje = Color(0xFF10B981)             // Crisp Signal Emerald Mint (ZOSTAJE / Success OK)
val NeonError = Color(0xFFEF4444)               // Precision Signal Crimson (Error / Alert)
val NeonIssued = Color(0xFF6366F1)              // Soft Indigo (Wydana)
val StatusWarning = Color(0xFFF59E0B)           // Warm Warning Amber
val ZoneViolet = Color(0xFFB388FF)              // Container Alley / Floor Zone Badge
val AdrAmber = Color(0xFFFF8F00)                // Hazmat / ADR Warning Accent

// Authentic Courier Brand Accents
val CarrierDhlYellow = Color(0xFFFACC15)        // DHL Canary Yellow
val CarrierDhlRed = Color(0xFFEF4444)           // DHL Express Red
val CarrierFedExPurple = Color(0xFFA855F7)      // FedEx Royal Purple
val CarrierFedExOrange = Color(0xFFFB923C)      // FedEx Orange

// Crisp Surface Gradients & Specular Rim Brushes
val CardGradientDark = Brush.verticalGradient(
    colors = listOf(SurfaceVariantDark.copy(alpha = 0.85f), SurfaceDark)
)

val SurfaceGradientCard = Brush.linearGradient(
    colors = listOf(SurfaceDark, DarkBackgroundElevated)
)

val GlowGradientCyan = Brush.linearGradient(
    colors = listOf(Color(0x28FFFFFF), Color.Transparent)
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
        Color(0x45FFFFFF),
        BorderDark
    )
)
