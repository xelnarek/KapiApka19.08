package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonB25
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.SurfaceDarkElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

fun Modifier.shimmerLoading(
    isLoading: Boolean = true,
    shimmerColors: List<Color> = listOf(
        Color.Transparent,
        NeonB25.copy(alpha = 0.14f),
        Color.Transparent
    ),
    durationMillis: Int = 1350
): Modifier = composed {
    if (!isLoading) return@composed this
    val transition = rememberInfiniteTransition(label = "shimmerLoading")
    val progress by transition.animateFloat(
        initialValue = -0.5f,
        targetValue = 1.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = durationMillis, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerTranslate"
    )
    this.drawWithContent {
        drawContent()
        val xStart = size.width * progress
        drawRect(
            brush = Brush.linearGradient(
                colors = shimmerColors,
                start = Offset(xStart - size.width * 0.4f, 0f),
                end = Offset(xStart + size.width * 0.4f, size.height)
            )
        )
    }
}

fun Modifier.opticalSweepSheen(
    enabled: Boolean = true,
    accentColor: Color = NeonB25,
    cycleDurationMillis: Int = 5200
): Modifier = composed {
    if (!enabled) return@composed this
    val transition = rememberInfiniteTransition(label = "opticalSweepSheen")
    val progress by transition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = cycleDurationMillis, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sweepPos"
    )
    this.drawWithContent {
        drawContent()
        val xCenter = size.width * progress
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.Transparent,
                    accentColor.copy(alpha = 0.08f),
                    Color.White.copy(alpha = 0.06f),
                    accentColor.copy(alpha = 0.08f),
                    Color.Transparent
                ),
                start = Offset(xCenter - size.width * 0.25f, 0f),
                end = Offset(xCenter + size.width * 0.25f, size.height)
            )
        )
    }
}

fun Modifier.pulseLoading(
    isPulsing: Boolean = true,
    minScale: Float = 0.94f,
    maxScale: Float = 1.06f,
    minAlpha: Float = 0.72f,
    maxAlpha: Float = 1.0f,
    durationMillis: Int = 1100
): Modifier = composed {
    if (!isPulsing) return@composed this
    val transition = rememberInfiniteTransition(label = "pulseLoading")
    val scale by transition.animateFloat(
        initialValue = minScale,
        targetValue = maxScale,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = durationMillis, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )
    val alpha by transition.animateFloat(
        initialValue = minAlpha,
        targetValue = maxAlpha,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = durationMillis, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
        this.alpha = alpha
    }
}

fun Modifier.pulseGlowBorder(
    isPulsing: Boolean = true,
    glowColor: Color = NeonB25,
    minWidth: Dp = 1.dp,
    maxWidth: Dp = 2.4.dp,
    shape: Shape = RoundedCornerShape(16.dp),
    durationMillis: Int = 1200
): Modifier = composed {
    if (!isPulsing) return@composed this
    val transition = rememberInfiniteTransition(label = "pulseGlowBorder")
    val fraction by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = durationMillis, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "borderPulseFrac"
    )
    val width = minWidth + (maxWidth - minWidth) * fraction
    val alpha = 0.38f + 0.48f * fraction
    this.border(width = width, color = glowColor.copy(alpha = alpha), shape = shape)
}

@Composable
fun ShimmerSkeletonBar(
    modifier: Modifier = Modifier,
    height: Dp = 14.dp,
    shape: Shape = RoundedCornerShape(8.dp),
    baseColor: Color = SurfaceDarkElevated
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(baseColor.copy(alpha = 0.65f))
            .shimmerLoading(isLoading = true)
    )
}

@Composable
fun ShimmerSkeletonCard(
    modifier: Modifier = Modifier,
    height: Dp = 96.dp,
    shape: Shape = RoundedCornerShape(14.dp)
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(SurfaceDarkElevated.copy(alpha = 0.55f))
            .border(1.dp, NeonB25.copy(alpha = 0.16f), shape)
            .shimmerLoading(isLoading = true)
            .padding(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ShimmerSkeletonBar(modifier = Modifier.fillMaxWidth(0.55f), height = 12.dp)
            ShimmerSkeletonBar(modifier = Modifier.fillMaxWidth(0.85f), height = 10.dp)
        }
    }
}

@Composable
fun ProcessingHUDIndicator(
    text: String,
    detail: String = "",
    accentColor: Color = NeonB25,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(accentColor.copy(alpha = 0.10f))
            .border(1.dp, accentColor.copy(alpha = 0.40f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                color = accentColor,
                strokeWidth = 2.2.dp,
                modifier = Modifier.size(22.dp)
            )
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(accentColor, CircleShape)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = text,
                color = TextPrimary,
                fontFamily = SpaceGroteskFontFamily,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold
            )
            if (detail.isNotBlank()) {
                Text(
                    text = detail,
                    color = TextSecondary,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp
                )
            }
        }
    }
}
