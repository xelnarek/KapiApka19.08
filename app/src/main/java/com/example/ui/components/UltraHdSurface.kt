package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BorderDark
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkBackgroundElevated
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonB25
import com.example.ui.theme.NeonPaton
import com.example.ui.theme.NeonZostaje
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceVariantDark
import kotlin.math.max

/**
 * Ultra-HD OLED Obsidian atmospheric backdrop with subtle corner optical blooms
 * and precision telemetry micro-dots. Zero visual clutter, razor-sharp instrument depth.
 */
fun Modifier.uhdAmbientBackdrop(
    primaryGlow: Color = NeonB25,
    secondaryGlow: Color = NeonZostaje,
    tertiaryGlow: Color = NeonPaton
): Modifier = this.drawBehind {
    drawRect(color = DarkBackground)

    val maxDim = max(size.width, size.height).coerceAtLeast(1f)
    // Top-left optical cyan bloom
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(primaryGlow.copy(alpha = 0.085f), Color.Transparent),
            center = Offset(size.width * 0.12f, size.height * 0.06f),
            radius = maxDim * 0.65f
        ),
        center = Offset(size.width * 0.12f, size.height * 0.06f),
        radius = maxDim * 0.65f
    )
    // Mid-right subtle violet depth bloom
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(tertiaryGlow.copy(alpha = 0.055f), Color.Transparent),
            center = Offset(size.width * 0.92f, size.height * 0.42f),
            radius = maxDim * 0.55f
        ),
        center = Offset(size.width * 0.92f, size.height * 0.42f),
        radius = maxDim * 0.55f
    )
    // Bottom-left laser emerald bloom
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(secondaryGlow.copy(alpha = 0.06f), Color.Transparent),
            center = Offset(size.width * 0.22f, size.height * 0.92f),
            radius = maxDim * 0.6f
        ),
        center = Offset(size.width * 0.22f, size.height * 0.92f),
        radius = maxDim * 0.6f
    )

    // Precision micro-dot grid (36dp pitch) for HDR cockpit texture
    val stepPx = 36.dp.toPx()
    val dotRadius = 0.85.dp.toPx()
    val dotColor = Color.White.copy(alpha = 0.032f)
    if (stepPx > 4f) {
        var x = stepPx * 0.5f
        while (x < size.width) {
            var y = stepPx * 0.5f
            while (y < size.height) {
                drawCircle(color = dotColor, radius = dotRadius, center = Offset(x, y))
                y += stepPx
            }
            x += stepPx
        }
    }
}

/**
 * Machined Obsidian Glass card surface with top optical sheen and vertical specular bevel border.
 */
fun Modifier.uhdGlassSurface(
    shape: Shape = RoundedCornerShape(16.dp),
    accentColor: Color? = null,
    highlighted: Boolean = false,
    borderWidth: Dp = 1.dp
): Modifier {
    val topSurface = if (highlighted) {
        (accentColor ?: NeonB25).copy(alpha = 0.14f)
    } else {
        SurfaceVariantDark.copy(alpha = 0.72f)
    }
    val midSurface = if (highlighted) SurfaceVariantDark.copy(alpha = 0.88f) else SurfaceDark
    val bottomSurface = DarkBackgroundElevated

    val topBorder = when {
        highlighted && accentColor != null -> accentColor.copy(alpha = 0.88f)
        accentColor != null -> accentColor.copy(alpha = 0.52f)
        else -> Color(0x45FFFFFF)
    }
    val bottomBorder = accentColor?.copy(alpha = if (highlighted) 0.36f else 0.18f) ?: BorderDark

    return this
        .clip(shape)
        .background(
            brush = Brush.verticalGradient(
                colors = listOf(topSurface, midSurface, bottomSurface)
            ),
            shape = shape
        )
        .border(
            width = borderWidth,
            brush = Brush.verticalGradient(colors = listOf(topBorder, bottomBorder)),
            shape = shape
        )
}

@Composable
fun UhdTelemetryPill(
    text: String,
    accent: Color,
    modifier: Modifier = Modifier,
    isPulsing: Boolean = false
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(
                Brush.horizontalGradient(
                    colors = listOf(accent.copy(alpha = 0.20f), accent.copy(alpha = 0.08f))
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(accent.copy(alpha = 0.75f), accent.copy(alpha = 0.28f))
                ),
                shape = RoundedCornerShape(8.dp)
            )
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .background(accent, CircleShape)
                .pulseLoading(
                    isPulsing = isPulsing,
                    minScale = 0.8f,
                    maxScale = 1.3f,
                    durationMillis = 900
                )
        )
        Text(
            text = text,
            color = accent,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 9.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.4.sp,
            maxLines = 1
        )
    }
}
