package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Core Obsidian Telemetry Palette
val DarkBackground = Color(0xFF05070B)
val DarkBackgroundElevated = Color(0xFF0B0F17)
val SurfaceDark = Color(0xFF111622)
val SurfaceCard = SurfaceDark
val SurfaceGlass = Color(0xEB111622)
val SurfaceObsidianGlass = SurfaceGlass
val SurfaceVariantDark = Color(0xFF182030)
val SurfaceDarkElevated = SurfaceVariantDark
val SurfaceCardHighlight = Color(0xFF212B40)
val SurfaceInput = Color(0xFF070A10)

// Borders & Strokes
val BorderDark = Color(0xFF242E42)
val BorderLight = Color(0xFF242E42)
val BorderGlow = Color(0x9938BDF8)
val BorderSpecular = Color(0x28FFFFFF)
val BorderAmber = Color(0x8CFBBF24)
val BorderGreen = Color(0x8C34D399)
val BorderPurple = Color(0x8CA78BFA)

// Typography Neutrals
val TextPrimary = Color(0xFFF8FAFC)
val TextSecondary = Color(0xFFCBD5E1)
val TextMuted = Color(0xFF8B99B0)
val TextAccent = Color(0xFF38BDF8)

// Sector & Telemetry Neon Accents
val NeonB25 = Color(0xFF38BDF8)
val SectorB25 = Color(0xFF7DD3FC)
val NeonB10 = Color(0xFF60A5FA)
val NeonPaton = Color(0xFFA78BFA)
val NeonWc = Color(0xFFFBBF24)
val NeonZostaje = Color(0xFF34D399)
val NeonError = Color(0xFFF43F5E)
val NeonIssued = Color(0xFF818CF8)
val StatusWarning = Color(0xFFF59E0B)
val ZoneViolet = Color(0xFFC084FC)
val AdrAmber = Color(0xFFFB923C)
val GlobalAmberGold = Color(0xFFFFD147)
val GlobalAmberBright = Color(0xFFFFE58F)

// Carrier Brand Colors
val CarrierDhlYellow = Color(0xFFFACC15)
val CarrierDhlRed = Color(0xFFEF4444)
val CarrierFedExPurple = Color(0xFFA855F7)
val CarrierFedExOrange = Color(0xFFFB923C)

// Gradients & Optical Brushes
val CardGradientDark = Brush.verticalGradient(
    colors = listOf(SurfaceVariantDark, SurfaceDark, DarkBackgroundElevated)
)

val SurfaceGradientCard = Brush.linearGradient(
    colors = listOf(SurfaceCardHighlight.copy(alpha = 0.72f), SurfaceDark)
)

val GlowGradientCyan = Brush.linearGradient(
    colors = listOf(NeonB25.copy(alpha = 0.28f), NeonB10.copy(alpha = 0.08f))
)

val GlowGradientGreen = Brush.linearGradient(
    colors = listOf(NeonZostaje.copy(alpha = 0.28f), NeonZostaje.copy(alpha = 0.06f))
)

val GlowGradientAmber = Brush.linearGradient(
    colors = listOf(GlobalAmberGold.copy(alpha = 0.28f), AdrAmber.copy(alpha = 0.06f))
)

val GlowGradientViolet = Brush.linearGradient(
    colors = listOf(NeonPaton.copy(alpha = 0.28f), ZoneViolet.copy(alpha = 0.06f))
)

val HeaderGradient = Brush.verticalGradient(
    colors = listOf(Color(0xFF101726), DarkBackgroundElevated, DarkBackground)
)

val SpecularBorderBrush = Brush.verticalGradient(
    colors = listOf(Color.White.copy(alpha = 0.26f), BorderDark.copy(alpha = 0.65f))
)
