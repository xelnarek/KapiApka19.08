package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Super Premium Matte Industrial Charcoal & Deep Graphite Palette (Anti-Glare, Eye-Safe)
val DarkBackground = Color(0xFF0C0E12)          // Deep Matte Obsidian (#0C0E12)
val DarkBackgroundElevated = Color(0xFF13171F)  // Elevated Matte Panel (#13171F)
val SurfaceDark = Color(0xFF181C24)             // Smooth Matte Titanium Surface (#181C24)
val SurfaceGlass = Color(0xE6181C24)            // Matte Frosted Glass Layer
val SurfaceVariantDark = Color(0xFF1E232E)       // Card & Section Container Background
val SurfaceCardHighlight = Color(0xFF252C3A)     // Elevated hover / header surface
val SurfaceInput = Color(0xFF0F1218)            // High contrast recessed matte input
val BorderDark = Color(0xFF28303E)              // Subtle Precision Titanium Border
val BorderLight = Color(0x22FFFFFF)             // Soft Matte Glass Border
val BorderGlow = Color(0x440EA5E9)              // Subtle Matte Cyan Border Accent

// Typography Colors (Crisp, High-Legibility Logistics Contrast)
val TextPrimary = Color(0xFFF1F5F9)            // Pure Crisp White/Slate Text
val TextSecondary = Color(0xFF94A3B8)          // Muted Slate Text (Eye-Safe)
val TextMuted = Color(0xFF64748B)              // Tertiary Subtle Gray
val TextAccent = Color(0xFF38BDF8)             // Soft Sky Blue Accent

// Accent & Status Indicators (Matte, Muted Luxury Tones - No Harsh Glare)
val NeonPaton = Color(0xFF8B5CF6)               // Matte Amethyst Violet (Paton)
val NeonB25 = Color(0xFF0EA5E9)                 // Matte Precision Cyan (B25 / Active)
val NeonB10 = Color(0xFF3B82F6)                 // Matte Sapphire Blue (B10)
val NeonWc = Color(0xFFD97706)                  // Matte Amber Ochre (WC / Awizacja / Oczekiwanie)
val NeonZostaje = Color(0xFF10B981)             // Matte Emerald Sage Green (Zostaje / Fizyczne przyjęcie)
val NeonError = Color(0xFFEF4444)               // Matte Crimson Rose (Błąd / Odrzucenie / Duplikat)
val NeonIssued = Color(0xFF6366F1)              // Matte Indigo (Wydana)
val StatusWarning = Color(0xFFF59E0B)           // Matte Warm Amber

// Subtle Ambient Gradients (Smooth & Non-Distracting)
val CardGradientDark = Brush.verticalGradient(
    colors = listOf(SurfaceDark, DarkBackgroundElevated)
)

val GlowGradientCyan = Brush.linearGradient(
    colors = listOf(NeonB25.copy(alpha = 0.15f), Color.Transparent)
)

val GlowGradientGreen = Brush.linearGradient(
    colors = listOf(NeonZostaje.copy(alpha = 0.15f), Color.Transparent)
)

val GlowGradientAmber = Brush.linearGradient(
    colors = listOf(NeonWc.copy(alpha = 0.15f), Color.Transparent)
)



