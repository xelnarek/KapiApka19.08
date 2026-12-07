package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BorderDark
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonB25
import com.example.ui.theme.NeonPaton
import com.example.ui.theme.NeonZostaje
import com.example.ui.theme.SurfaceDarkElevated
import com.example.ui.theme.SurfaceObsidianGlass
import com.example.ui.theme.TextPrimary

fun Modifier.uhdAmbientBackdrop(
    primaryGlow: Color = NeonB25,
    secondaryGlow: Color = NeonZostaje,
    tertiaryGlow: Color = NeonPaton
): Modifier = this
    .background(DarkBackground)
    .drawBehind {
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(primaryGlow.copy(alpha = 0.08f), Color.Transparent),
                center = Offset(size.width * 0.16f, size.height * 0.10f),
                radius = maxOf(size.width, size.height) * 0.65f
            )
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(secondaryGlow.copy(alpha = 0.06f), Color.Transparent),
                center = Offset(size.width * 0.88f, size.height * 0.78f),
                radius = maxOf(size.width, size.height) * 0.60f
            )
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(tertiaryGlow.copy(alpha = 0.04f), Color.Transparent),
                center = Offset(size.width * 0.50f, size.height * 0.45f),
                radius = maxOf(size.width, size.height) * 0.55f
            )
        )
    }

fun Modifier.uhdGlassSurface(
    shape: Shape = RoundedCornerShape(16.dp),
    accentColor: Color? = NeonB25,
    highlighted: Boolean = false,
    borderWidth: Dp = 1.dp
): Modifier {
    val resolvedAccent = accentColor ?: NeonB25
    val surfaceBrush = Brush.verticalGradient(
        colors = listOf(
            if (highlighted) SurfaceDarkElevated.copy(alpha = 0.96f) else SurfaceObsidianGlass.copy(alpha = 0.94f),
            DarkBackground.copy(alpha = 0.96f)
        )
    )
    val borderColor = when {
        highlighted -> resolvedAccent.copy(alpha = 0.62f)
        accentColor != null -> accentColor.copy(alpha = 0.24f)
        else -> BorderDark.copy(alpha = 0.85f)
    }
    return this
        .clip(shape)
        .background(surfaceBrush, shape)
        .border(borderWidth, borderColor, shape)
}

fun Modifier.tactilePressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.96f
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "tactilePressScale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
fun UhdTelemetryPill(
    label: String,
    accentColor: Color = NeonB25,
    modifier: Modifier = Modifier,
    showDot: Boolean = true
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(accentColor.copy(alpha = 0.14f))
            .border(1.dp, accentColor.copy(alpha = 0.45f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (showDot) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(accentColor, CircleShape)
            )
        }
        Text(
            text = label,
            color = TextPrimary,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
