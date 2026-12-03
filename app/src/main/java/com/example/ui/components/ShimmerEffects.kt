package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BorderDark
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonB25
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceInput
import com.example.ui.theme.SurfaceVariantDark
import com.example.ui.theme.TextSecondary

/**
 * Modifier nakładający płynną animację Shimmer (przepływający gradient światła).
 * Odczyt stanu animacji odbywa się wyłącznie w fazie Draw (drawWithContent),
 * eliminując zbędne rekompozycje 60-120fps oraz layout jitter z onGloballyPositioned.
 */
fun Modifier.shimmerLoading(
    isLoading: Boolean = true,
    shimmerColors: List<Color> = listOf(
        Color.Transparent,
        Color(0x267DD3FC),
        Color(0x52FFFFFF),
        Color(0x267DD3FC),
        Color.Transparent
    ),
    durationMillis: Int = 1150
): Modifier = composed {
    if (!isLoading) return@composed this

    val transition = rememberInfiniteTransition(label = "shimmerTransition")
    val translateAnimState = transition.animateFloat(
        initialValue = -1.1f,
        targetValue = 2.1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = durationMillis, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerTranslate"
    )

    this.drawWithContent {
        drawContent()
        val width = size.width
        val height = size.height
        if (width > 1f && height > 1f) {
            val bandWidth = width * 0.72f
            val startX = translateAnimState.value * width
            val endX = startX + bandWidth

            drawRect(
                brush = Brush.linearGradient(
                    colors = shimmerColors,
                    start = Offset(startX, 0f),
                    end = Offset(endX, height)
                )
            )
        }
    }
}

/**
 * Okresowy, subtelny refleks optyczny (specular glint) na kartach premium i panelach hero.
 * Działa w fazie Draw bez rekompozycji.
 */
fun Modifier.opticalSweepSheen(
    enabled: Boolean = true,
    accentColor: Color = NeonB25,
    cycleDurationMillis: Int = 4600
): Modifier = composed {
    if (!enabled) return@composed this

    val transition = rememberInfiniteTransition(label = "opticalSweepTransition")
    val progressState = transition.animateFloat(
        initialValue = -0.5f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = cycleDurationMillis
                -0.5f at 0 using FastOutSlowInEasing
                1.6f at 850 using FastOutSlowInEasing
                1.6f at cycleDurationMillis using LinearEasing
            },
            repeatMode = RepeatMode.Restart
        ),
        label = "opticalSweep"
    )

    val sheenColors = listOf(
        Color.Transparent,
        accentColor.copy(alpha = 0.08f),
        Color.White.copy(alpha = 0.14f),
        accentColor.copy(alpha = 0.08f),
        Color.Transparent
    )

    this.drawWithContent {
        drawContent()
        val p = progressState.value
        if (p in -0.45f..1.55f && size.width > 1f && size.height > 1f) {
            val w = size.width
            val h = size.height
            val startX = p * w
            drawRect(
                brush = Brush.linearGradient(
                    colors = sheenColors,
                    start = Offset(startX - w * 0.25f, 0f),
                    end = Offset(startX + w * 0.25f, h)
                )
            )
        }
    }
}

/**
 * Modifier nakładający pulsowanie (Pulse) na przezroczystość oraz delikatne skalowanie
 * bez rekompozycji Compose — odczyt wyłącznie w graphicsLayer.
 */
fun Modifier.pulseLoading(
    isPulsing: Boolean = true,
    minScale: Float = 0.982f,
    maxScale: Float = 1.018f,
    minAlpha: Float = 0.65f,
    maxAlpha: Float = 1.0f,
    durationMillis: Int = 850
): Modifier = composed {
    if (!isPulsing) return@composed this

    val transition = rememberInfiniteTransition(label = "pulseTransition")
    val scaleState = transition.animateFloat(
        initialValue = minScale,
        targetValue = maxScale,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = durationMillis, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )
    val alphaState = transition.animateFloat(
        initialValue = minAlpha,
        targetValue = maxAlpha,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = durationMillis, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    this.graphicsLayer {
        val s = scaleState.value
        this.scaleX = s
        this.scaleY = s
        this.alpha = alphaState.value
    }
}

/**
 * Pulsująca, neonowa ramka (Glow Border) rysowana w fazie Draw (zero rekompozycji na klatkę).
 */
fun Modifier.pulseGlowBorder(
    isPulsing: Boolean = true,
    glowColor: Color = NeonB25,
    minWidth: Dp = 1.dp,
    maxWidth: Dp = 2.4.dp,
    shape: Shape = RoundedCornerShape(16.dp),
    durationMillis: Int = 750
): Modifier = composed {
    if (!isPulsing) return@composed this

    val transition = rememberInfiniteTransition(label = "borderGlowTransition")
    val pulseState = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = durationMillis, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "borderPulse"
    )

    this.drawWithContent {
        drawContent()
        val pulseFraction = pulseState.value
        val glowAlpha = 0.34f + (0.66f * pulseFraction)
        val strokePx = lerp(minWidth, maxWidth, pulseFraction).toPx()
        val outline = shape.createOutline(size, layoutDirection, this)
        drawOutline(
            outline = outline,
            color = glowColor.copy(alpha = glowAlpha),
            style = Stroke(width = strokePx)
        )
    }
}

/**
 * Szkieletowa belka Shimmer (Skeleton Placeholder) do symulacji wczytywania danych.
 */
@Composable
fun ShimmerSkeletonBar(
    modifier: Modifier = Modifier,
    height: Dp = 16.dp,
    shape: Shape = RoundedCornerShape(6.dp),
    baseColor: Color = SurfaceInput
) {
    Box(
        modifier = modifier
            .height(height)
            .clip(shape)
            .background(baseColor)
            .shimmerLoading(isLoading = true)
    )
}

/**
 * Karta szkieletowa Shimmer (Skeleton Card) do reprezentacji kafelków i list.
 */
@Composable
fun ShimmerSkeletonCard(
    modifier: Modifier = Modifier,
    height: Dp = 72.dp,
    shape: Shape = RoundedCornerShape(14.dp)
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(SurfaceDark)
            .border(1.dp, BorderDark, shape)
            .shimmerLoading(isLoading = true)
    ) {
        Column(
            modifier = Modifier
                .padding(12.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ShimmerSkeletonBar(modifier = Modifier.width(130.dp), height = 14.dp)
            ShimmerSkeletonBar(modifier = Modifier.fillMaxWidth(0.75f), height = 10.dp)
        }
    }
}

/**
 * Pasek wskaźnika przetwarzania HUD z pulsującą diodą i tekstem Shimmer
 * dla panelu skanera i paneli generowania raportów.
 */
@Composable
fun ProcessingHUDIndicator(
    text: String = "PRZETWARZANIE DANYCH...",
    detail: String = "Weryfikacja sumy kontrolnej i zapis w bazie SQLite",
    accentColor: Color = NeonB25,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(
                        accentColor.copy(alpha = 0.16f),
                        SurfaceVariantDark.copy(alpha = 0.85f),
                        accentColor.copy(alpha = 0.16f)
                    )
                )
            )
            .border(1.dp, accentColor.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(accentColor)
                    .pulseLoading(minScale = 0.75f, maxScale = 1.35f, durationMillis = 500)
            )

            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = text,
                    color = accentColor,
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.6.sp,
                    modifier = Modifier.shimmerLoading(
                        shimmerColors = listOf(
                            accentColor.copy(alpha = 0.4f),
                            Color.White,
                            accentColor.copy(alpha = 0.4f)
                        )
                    )
                )
                if (detail.isNotBlank()) {
                    Text(
                        text = detail,
                        color = TextSecondary,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(SurfaceDark.copy(alpha = 0.8f))
                .border(1.dp, accentColor.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                .padding(horizontal = 7.dp, vertical = 3.dp)
        ) {
            Text(
                "LIVE",
                color = accentColor,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
