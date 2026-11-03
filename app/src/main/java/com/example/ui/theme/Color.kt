package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// ============================================================================
// Ultra-HD High-Contrast Cyber-Industrial Logistics Palette (Razor-Sharp, Vibrant)
// ============================================================================

// Backgrounds & Surface Depths (Pitch Obsidian Canvas for Maximum Contrast)
val DarkBackground = Color(0xFF030712)          // Pure Pitch Obsidian Midnight Canvas
val DarkBackgroundElevated = Color(0xFF0B1120)  // Deep Cockpit Slate Base Panel
val SurfaceDark = Color(0xFF0F172A)             // Rich Dark Titanium Slate Surface
val SurfaceGlass = Color(0xF20F172A)            // Crisp Frosted Glass Layer
val SurfaceVariantDark = Color(0xFF162036)       // Elevated Card & Section Container
val SurfaceCardHighlight = Color(0xFF1E293B)     // Specular Highlight Surface
val SurfaceInput = Color(0xFF060A13)            // Deep Recessed High-Contrast Chamber

// Precision High-Definition Borders
val BorderDark = Color(0xFF1E293B)              // Crisp Structural Border
val BorderLight = Color(0x4D38BDF8)             // Crisp Laser Hairline Border
val BorderGlow = Color(0x9900F0FF)              // High-Definition Electric Cyan Rim Glow
val BorderSpecular = Color(0x66FFFFFF)          // High-Luminance Crisp Specular Rim
val BorderAmber = Color(0x99FFB300)             // Crisp Amber Rim
val BorderGreen = Color(0x9900E676)             // Crisp Emerald Rim
val BorderPurple = Color(0x99B026FF)            // Crisp Amethyst Rim

// Typography Colors (Maximum Crispness & Subpixel Contrast)
val TextPrimary = Color(0xFFFFFFFF)            // 100% Pure Brilliant White
val TextSecondary = Color(0xFFCBD5E1)          // Crisp Light Slate Silver (Ultra-Readable)
val TextMuted = Color(0xFF8193B0)              // Clean Mid Slate (No Blurriness)
val TextAccent = Color(0xFF00F0FF)             // Laser Cyan Accent

// Sector & Status Accents (Vivid, High-Luminance Laser Tones - Zero Dullness)
val NeonPaton = Color(0xFFB026FF)               // Laser Royal Amethyst (PATON)
val NeonB25 = Color(0xFF00F0FF)                 // Ultra-Crisp Laser Cyan (B25 / Active)
val NeonB10 = Color(0xFF3882F6)                 // Electric Sapphire Cobalt (B10)
val NeonWc = Color(0xFFFFB300)                  // Intense High-Energy Amber Gold (WC / Awizacja)
val NeonZostaje = Color(0xFF00E676)             // Electric Neon Emerald Green (ZOSTAJE)
val NeonError = Color(0xFFFF1744)               // Laser Hyper Crimson (Błąd / Odrzucenie)
val NeonIssued = Color(0xFF6366F1)              // Vivid Royal Indigo (Wydana)
val StatusWarning = Color(0xFFFF9100)           // Blaze Orange Amber

// Authentic Courier Brand Accents
val CarrierDhlYellow = Color(0xFFFFCC00)        // Official DHL Brilliant Canary Yellow
val CarrierDhlRed = Color(0xFFD40511)           // Official DHL Flame Red
val CarrierFedExPurple = Color(0xFF7C3AED)      // Official FedEx Deep Royal Violet
val CarrierFedExOrange = Color(0xFFFF6600)      // Official FedEx Blaze Orange

// Razor-Sharp Ambient Gradients & Specular Edge Brushes
val CardGradientDark = Brush.verticalGradient(
    colors = listOf(SurfaceDark, DarkBackgroundElevated)
)

val SurfaceGradientCard = Brush.linearGradient(
    colors = listOf(SurfaceDark, SurfaceVariantDark)
)

val GlowGradientCyan = Brush.linearGradient(
    colors = listOf(NeonB25.copy(alpha = 0.35f), Color.Transparent)
)

val GlowGradientGreen = Brush.linearGradient(
    colors = listOf(NeonZostaje.copy(alpha = 0.35f), Color.Transparent)
)

val GlowGradientAmber = Brush.linearGradient(
    colors = listOf(NeonWc.copy(alpha = 0.35f), Color.Transparent)
)

val GlowGradientViolet = Brush.linearGradient(
    colors = listOf(NeonPaton.copy(alpha = 0.35f), Color.Transparent)
)

val HeaderGradient = Brush.verticalGradient(
    colors = listOf(Color(0xFF0A1020), DarkBackground)
)

val SpecularBorderBrush = Brush.linearGradient(
    colors = listOf(
        Color(0x9938BDF8),
        Color(0x221E293B),
        Color(0x88B026FF)
    )
)
