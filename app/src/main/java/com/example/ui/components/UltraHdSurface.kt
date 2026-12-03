package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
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
 * and precision telemetry micro-dots. Cached per layout size to keep 60-120fps scrolling
 * and draw passes free of per-frame Brush/Offset allocations.
 */
fun Modifier.uhdAmbientBackdrop(
    primaryGlow: Color = NeonB25,
    secondaryGlow: Color = NeonZostaje,
    tertiaryGlow: Color = NeonPaton
): Modifier = this.drawWithCache {
    val maxDim = max(size.width, size.height).coerceAtLeast(1f)

    val topLeftCenter = Offset(size.width * 0.12f, size.height * 0.06f)
    val topLeftRadius = maxDim * 0.68f
    val topLeftBrush = Brush.radialGradient(
        colors = listOf(primaryGlow.copy(alpha = 0.095f), primaryGlow.copy(alpha = 0.025f), Color.Transparent),
        center = topLeftCenter,
        radius = topLeftRadius
    )

    val midRightCenter = Offset(size.width * 0.92f, size.height * 0.42f)
    val midRightRadius = maxDim * 0.56f
    val midRightBrush = Brush.radialGradient(
        colors = listOf(tertiaryGlow.copy(alpha = 0.060f), Color.Transparent),
        center = midRightCenter,
        radius = midRightRadius
    )

    val bottomLeftCenter = Offset(size.width * 0.22f, size.height * 0.92f)
    val bottomLeftRadius = maxDim * 0.62f
    val bottomLeftBrush = Brush.radialGradient(
        colors = listOf(secondaryGlow.copy(alpha = 0.065f), Color.Transparent),
        center = bottomLeftCenter,
        radius = bottomLeftRadius
    )

    // Precompute micro-dot grid offsets once per size and render in one drawPoints GPU call
    val stepPx = 36.dp.toPx()
    val dotDiameterPx = 1.7.dp.toPx()
    val dotColor = Color.White.copy(alpha = 0.036f)
    val canvasW = size.width
    val canvasH = size.height
    val dotOffsets = if (stepPx > 4f) {
        buildList {
            var x = stepPx * 0.5f
            while (x < canvasW) {
                var y = stepPx * 0.5f
                while (y < canvasH) {
                    add(Offset(x, y))
                    y += stepPx
                }
                x += stepPx
            }
        }
    } else {
        emptyList()
    }

    onDrawBehind {
        drawRect(color = DarkBackground)
        drawCircle(brush = topLeftBrush, center = topLeftCenter, radius = topLeftRadius)
        drawCircle(brush = midRightBrush, center = midRightCenter, radius = midRightRadius)
        drawCircle(brush = bottomLeftBrush, center = bottomLeftCenter, radius = bottomLeftRadius)
        if (dotOffsets.isNotEmpty()) {
            drawPoints(
                points = dotOffsets,
                pointMode = PointMode.Points,
                color = dotColor,
                strokeWidth = dotDiameterPx,
                cap = StrokeCap.Round
            )
        }
    }
}

/**
 * Machined Obsidian Glass card surface with cached gradients, vertical specular bevel border,
 * and a razor-sharp top optical edge highlight for premium HDR depth.
 */
fun Modifier.uhdGlassSurface(
    shape: Shape = RoundedCornerShape(16.dp),
    accentColor: Color? = null,
    highlighted: Boolean = false,
    borderWidth: Dp = 1.dp
): Modifier {
    val topSurface = if (highlighted) {
        (accentColor ?: NeonB25).copy(alpha = 0.16f)
    } else {
        SurfaceVariantDark.copy(alpha = 0.74f)
    }
    val midSurface = if (highlighted) SurfaceVariantDark.copy(alpha = 0.90f) else SurfaceDark
    val bottomSurface = DarkBackgroundElevated

    val topBorder = when {
        highlighted && accentColor != null -> accentColor.copy(alpha = 0.90f)
        accentColor != null -> accentColor.copy(alpha = 0.54f)
        else -> Color(0x4AFFFFFF)
    }
    val bottomBorder = accentColor?.copy(alpha = if (highlighted) 0.36f else 0.18f) ?: BorderDark
    val rimColor = (accentColor ?: Color.White).copy(alpha = if (highlighted) 0.34f else 0.16f)

    return this
        .clip(shape)
        .background(
            brush = Brush.verticalGradient(
                colors = listOf(topSurface, midSurface, bottomSurface)
            ),
            shape = shape
        )
        .drawWithContent {
            drawContent()
            // Subtle horizontal optical rim light across the top glass chamfer
            val inset = 12.dp.toPx().coerceAtMost(size.width * 0.2f)
            if (size.width > inset * 2f) {
                drawLine(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, rimColor, Color.Transparent),
                        startX = inset,
                        endX = size.width - inset
                    ),
                    start = Offset(inset, 0.75.dp.toPx()),
                    end = Offset(size.width - inset, 0.75.dp.toPx()),
                    strokeWidth = 1.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }
        .border(
            width = borderWidth,
            brush = Brush.verticalGradient(colors = listOf(topBorder, bottomBorder)),
            shape = shape
        )
}

/**
 * Tactile spring scale micro-interaction driven strictly inside graphicsLayer
 * so press feedback adds zero Compose recompositions.
 */
fun Modifier.tactilePressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.972f
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scaleState = animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        label = "tactilePressScale"
    )
    this.graphicsLayer {
        val s = scaleState.value
        scaleX = s
        scaleY = s
    }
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
