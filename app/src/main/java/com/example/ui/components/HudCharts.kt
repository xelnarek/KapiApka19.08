package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BorderDark
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MetricMonoStyle
import com.example.ui.theme.NeonB10
import com.example.ui.theme.NeonB25
import com.example.ui.theme.NeonPaton
import com.example.ui.theme.NeonWc
import com.example.ui.theme.NeonZostaje
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.SurfaceInput
import com.example.ui.theme.SurfaceVariantDark
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Kołowy wskaźnik postępu HUD rysowany na Canvas z animacją sprężynową (spring).
 */
@Composable
fun SectorRingGauge(
    progress: Float,
    accentColor: Color,
    centerLabel: String,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    strokeWidth: Dp = 4.5.dp,
    isComplete: Boolean = false
) {
    val clamped = progress.coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = clamped,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "sectorRingProgress"
    )
    val effectiveColor = if (isComplete) NeonZostaje else accentColor

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            val topLeft = Offset(inset, inset)

            // Subtelna poświata wewnętrzna dla aktywnego wskaźnika
            if (animatedProgress > 0f) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            effectiveColor.copy(alpha = if (isComplete) 0.26f else 0.16f),
                            Color.Transparent
                        )
                    ),
                    radius = this.size.minDimension / 2f
                )
            }

            // Precyzyjne znaczniki stopniowe co 45 stopni
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val tickOuter = this.size.minDimension / 2f
            val tickInner = tickOuter - 2.2.dp.toPx()
            for (deg in 0 until 360 step 45) {
                val rad = Math.toRadians(deg.toDouble())
                val cos = kotlin.math.cos(rad).toFloat()
                val sin = kotlin.math.sin(rad).toFloat()
                drawLine(
                    color = Color.White.copy(alpha = 0.16f),
                    start = Offset(center.x + tickInner * cos, center.y + tickInner * sin),
                    end = Offset(center.x + tickOuter * cos, center.y + tickOuter * sin),
                    strokeWidth = 0.9.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Tor tła pierścienia
            drawArc(
                color = SurfaceInput,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Poświata zewnętrzna łuku postępu
            if (animatedProgress > 0f) {
                drawArc(
                    color = effectiveColor.copy(alpha = 0.22f),
                    startAngle = -90f,
                    sweepAngle = 360f * animatedProgress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx + 3.dp.toPx(), cap = StrokeCap.Round)
                )
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(effectiveColor.copy(alpha = 0.72f), effectiveColor, Color.White.copy(alpha = 0.9f), effectiveColor)
                    ),
                    startAngle = -90f,
                    sweepAngle = 360f * animatedProgress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }

        Text(
            text = centerLabel,
            color = if (isComplete) NeonZostaje else TextPrimary,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = if (size >= 44.dp) 10.sp else 8.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1
        )
    }
}

/**
 * Taktyczne narożniki celownika HUD rysowane na Canvas jako tło dla karty statusu skanu.
 */
@Composable
fun HudReticleCornerOverlay(
    accentColor: Color,
    modifier: Modifier = Modifier,
    cornerLength: Dp = 14.dp,
    strokeWidth: Dp = 2.dp
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val len = cornerLength.toPx()
        val stroke = strokeWidth.toPx()
        val inset = 6.dp.toPx()
        val bracketColor = accentColor.copy(alpha = 0.72f)
        val tickColor = accentColor.copy(alpha = 0.28f)

        // Subtelna poświata wewnętrzna HUD
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(accentColor.copy(alpha = 0.055f), Color.Transparent)
            ),
            topLeft = Offset(inset, inset),
            size = Size((w - inset * 2).coerceAtLeast(0f), (h - inset * 2).coerceAtLeast(0f)),
            cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
        )

        // Lewy górny
        drawLine(bracketColor, Offset(inset, inset), Offset(inset + len, inset), stroke, cap = StrokeCap.Round)
        drawLine(bracketColor, Offset(inset, inset), Offset(inset, inset + len), stroke, cap = StrokeCap.Round)

        // Prawy górny
        drawLine(bracketColor, Offset(w - inset, inset), Offset(w - inset - len, inset), stroke, cap = StrokeCap.Round)
        drawLine(bracketColor, Offset(w - inset, inset), Offset(w - inset, inset + len), stroke, cap = StrokeCap.Round)

        // Lewy dolny
        drawLine(bracketColor, Offset(inset, h - inset), Offset(inset + len, h - inset), stroke, cap = StrokeCap.Round)
        drawLine(bracketColor, Offset(inset, h - inset), Offset(inset, h - inset - len), stroke, cap = StrokeCap.Round)

        // Prawy dolny
        drawLine(bracketColor, Offset(w - inset, h - inset), Offset(w - inset - len, h - inset), stroke, cap = StrokeCap.Round)
        drawLine(bracketColor, Offset(w - inset, h - inset), Offset(w - inset, h - inset - len), stroke, cap = StrokeCap.Round)

        // Środkowe znaczniki osi celownika
        if (w > len * 3f) {
            val midX = w / 2f
            val tickW = 8.dp.toPx()
            drawLine(tickColor, Offset(midX - tickW, inset), Offset(midX + tickW, inset), 1.dp.toPx(), cap = StrokeCap.Round)
            drawLine(tickColor, Offset(midX - tickW, h - inset), Offset(midX + tickW, h - inset), 1.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}

/**
 * Wielosegmentowy wykres kołowy (Donut HUD) dla rozkładu wydań na sektory,
 * wraz z legendą i przyjaznym stanem pustym (Empty State) gdy brak wydań.
 */
@Composable
fun ShiftSectorDonutChart(
    sectorCounts: Map<String, Int>,
    totalIssued: Int,
    modifier: Modifier = Modifier
) {
    val sectorOrder = listOf(
        Triple("PATON", NeonPaton, "Paton"),
        Triple("B25", NeonB25, "B25"),
        Triple("B10", NeonB10, "B10"),
        Triple("WC", NeonWc, "WC"),
        Triple("ZOSTAJE", NeonZostaje, "Zostaje")
    )

    if (totalIssued <= 0) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .uhdGlassSurface(shape = RoundedCornerShape(14.dp))
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(SurfaceVariantDark)
                    .border(1.dp, NeonB25.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.PieChart,
                    contentDescription = "Brak danych wykresu",
                    tint = NeonB25,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "OCZEKIWANIE NA PIERWSZE WYDANIA",
                    color = TextPrimary,
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Wykres rozkładu sektorów wypełni się automatycznie po zeskanowaniu paczek do wysyłki.",
                    color = TextSecondary,
                    fontSize = 10.sp,
                    lineHeight = 14.sp
                )
            }
        }
        return
    }

    val animatedFill by animateFloatAsState(
        targetValue = 1f,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "donutReveal"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .uhdGlassSurface(shape = RoundedCornerShape(14.dp), accentColor = NeonB25)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Pierścień Canvas Donut
        Box(
            modifier = Modifier.size(98.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokePx = 12.dp.toPx()
                val inset = strokePx / 2f
                val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
                val topLeft = Offset(inset, inset)

                drawArc(
                    color = SurfaceInput,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx)
                )

                var startAngle = -90f
                val gapDegrees = 4f
                val activeSegments = sectorOrder.mapNotNull { (key, color, _) ->
                    val count = sectorCounts[key] ?: 0
                    if (count > 0) key to Pair(color, count) else null
                }
                val totalGap = if (activeSegments.size > 1) gapDegrees * activeSegments.size else 0f
                val availableAngle = (360f - totalGap).coerceAtLeast(0f) * animatedFill

                activeSegments.forEach { (_, pair) ->
                    val (color, count) = pair
                    val sweep = (count.toFloat() / totalIssued.toFloat()) * availableAngle
                    if (sweep > 0.5f) {
                        drawArc(
                            color = color,
                            startAngle = startAngle,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                    }
                    startAngle += sweep + gapDegrees
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "$totalIssued",
                    style = MetricMonoStyle,
                    fontSize = 18.sp,
                    color = TextPrimary
                )
                Text(
                    text = "WYDANYCH",
                    color = TextMuted,
                    fontSize = 7.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp
                )
            }
        }

        // Legenda sektorów
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            sectorOrder.forEach { (key, color, displayLabel) ->
                val count = sectorCounts[key] ?: 0
                val pct = ((count.toFloat() / totalIssued.toFloat()) * 100f).toInt()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(if (count > 0) color else TextMuted.copy(alpha = 0.4f), CircleShape)
                        )
                        Text(
                            text = displayLabel.uppercase(),
                            color = if (count > 0) TextPrimary else TextMuted,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "$count szt",
                            color = if (count > 0) color else TextMuted,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "$pct%",
                            color = TextSecondary,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 9.5.sp,
                            modifier = Modifier.width(30.dp)
                        )
                    }
                }
            }
        }
    }
}
