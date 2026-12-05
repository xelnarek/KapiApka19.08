package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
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
import kotlin.math.cos
import kotlin.math.sin

private val RING_TICK_UNIT_VECTORS: List<Pair<Float, Float>> = (0 until 360 step 45).map { deg ->
    val rad = Math.toRadians(deg.toDouble())
    cos(rad).toFloat() to sin(rad).toFloat()
}

/**
 * Kołowy wskaźnik postępu HUD rysowany na Canvas z animacją sprężynową (spring),
 * buforowanymi gradientami i świetlistym punktem wiodącym łuku.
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
    val animatedProgressState = animateFloatAsState(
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val strokePx = strokeWidth.toPx()
                    val inset = strokePx / 2f
                    val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
                    val topLeft = Offset(inset, inset)
                    val center = Offset(this.size.width / 2f, this.size.height / 2f)
                    val tickOuter = this.size.minDimension / 2f
                    val tickInner = tickOuter - 2.2.dp.toPx()
                    val arcRadius = (this.size.minDimension - strokePx) / 2f

                    val radialGlowBrush = Brush.radialGradient(
                        colors = listOf(
                            effectiveColor.copy(alpha = if (isComplete) 0.28f else 0.16f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = tickOuter.coerceAtLeast(1f)
                    )
                    // Align gradient seam to -90deg (12 o'clock) by putting identical bright-start/bright-end stops
                    val arcBrush = Brush.sweepGradient(
                        0.0f to effectiveColor.copy(alpha = 0.90f),
                        0.25f to effectiveColor,
                        0.55f to Color.White.copy(alpha = 0.85f),
                        0.75f to effectiveColor.copy(alpha = 0.80f),
                        1.0f to effectiveColor.copy(alpha = 0.90f),
                        center = center
                    )

                    val tickLines = RING_TICK_UNIT_VECTORS.map { (c, s) ->
                        Offset(center.x + tickInner * c, center.y + tickInner * s) to
                            Offset(center.x + tickOuter * c, center.y + tickOuter * s)
                    }
                    val tickStrokePx = 0.9.dp.toPx()
                    val glowStroke = Stroke(width = strokePx + 3.dp.toPx(), cap = StrokeCap.Round)
                    val mainStroke = Stroke(width = strokePx, cap = StrokeCap.Round)
                    val tipOuterRadius = strokePx * 0.95f
                    val tipCoreRadius = strokePx * 0.42f

                    onDrawBehind {
                        val animProgress = animatedProgressState.value
                        if (animProgress > 0f) {
                            drawCircle(brush = radialGlowBrush, center = center, radius = tickOuter)
                        }

                        for ((start, end) in tickLines) {
                            drawLine(
                                color = Color.White.copy(alpha = 0.16f),
                                start = start,
                                end = end,
                                strokeWidth = tickStrokePx,
                                cap = StrokeCap.Round
                            )
                        }

                        drawArc(
                            color = SurfaceInput,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = mainStroke
                        )

                        if (animProgress > 0f) {
                            val sweepDeg = 360f * animProgress
                            drawArc(
                                color = effectiveColor.copy(alpha = 0.24f),
                                startAngle = -90f,
                                sweepAngle = sweepDeg,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = glowStroke
                            )
                            drawArc(
                                brush = arcBrush,
                                startAngle = -90f,
                                sweepAngle = sweepDeg,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = mainStroke
                            )
                            if (animProgress in 0.02f..0.99f) {
                                val tipRad = Math.toRadians((-90f + sweepDeg).toDouble())
                                val tipOffset = Offset(
                                    x = center.x + arcRadius * cos(tipRad).toFloat(),
                                    y = center.y + arcRadius * sin(tipRad).toFloat()
                                )
                                drawCircle(
                                    color = effectiveColor.copy(alpha = 0.48f),
                                    radius = tipOuterRadius,
                                    center = tipOffset
                                )
                                drawCircle(
                                    color = Color.White,
                                    radius = tipCoreRadius,
                                    center = tipOffset
                                )
                            }
                        }
                    }
                }
        )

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
 * Taktyczne narożniki celownika HUD rysowane z cache'owaniem geometrii i gradientu.
 */
@Composable
fun HudReticleCornerOverlay(
    accentColor: Color,
    modifier: Modifier = Modifier,
    cornerLength: Dp = 14.dp,
    strokeWidth: Dp = 2.dp
) {
    Box(
        modifier = modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val len = cornerLength.toPx()
            val stroke = strokeWidth.toPx()
            val inset = 6.dp.toPx()
            val bracketColor = accentColor.copy(alpha = 0.74f)
            val tickColor = accentColor.copy(alpha = 0.30f)
            val cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
            val innerSize = Size((w - inset * 2).coerceAtLeast(0f), (h - inset * 2).coerceAtLeast(0f))
            val innerBrush = Brush.verticalGradient(
                colors = listOf(accentColor.copy(alpha = 0.055f), Color.Transparent)
            )
            val tickStroke = 1.dp.toPx()

            onDrawBehind {
                drawRoundRect(
                    brush = innerBrush,
                    topLeft = Offset(inset, inset),
                    size = innerSize,
                    cornerRadius = cornerRadius
                )

                drawLine(bracketColor, Offset(inset, inset), Offset(inset + len, inset), stroke, cap = StrokeCap.Round)
                drawLine(bracketColor, Offset(inset, inset), Offset(inset, inset + len), stroke, cap = StrokeCap.Round)

                drawLine(bracketColor, Offset(w - inset, inset), Offset(w - inset - len, inset), stroke, cap = StrokeCap.Round)
                drawLine(bracketColor, Offset(w - inset, inset), Offset(w - inset, inset + len), stroke, cap = StrokeCap.Round)

                drawLine(bracketColor, Offset(inset, h - inset), Offset(inset + len, h - inset), stroke, cap = StrokeCap.Round)
                drawLine(bracketColor, Offset(inset, h - inset), Offset(inset, h - inset - len), stroke, cap = StrokeCap.Round)

                drawLine(bracketColor, Offset(w - inset, h - inset), Offset(w - inset - len, h - inset), stroke, cap = StrokeCap.Round)
                drawLine(bracketColor, Offset(w - inset, h - inset), Offset(w - inset, h - inset - len), stroke, cap = StrokeCap.Round)

                if (w > len * 3f) {
                    val midX = w / 2f
                    val tickW = 8.dp.toPx()
                    drawLine(tickColor, Offset(midX - tickW, inset), Offset(midX + tickW, inset), tickStroke, cap = StrokeCap.Round)
                    drawLine(tickColor, Offset(midX - tickW, h - inset), Offset(midX + tickW, h - inset), tickStroke, cap = StrokeCap.Round)
                }
            }
        }
    )
}

/**
 * Wielosegmentowy wykres kołowy (Donut HUD) dla rozkładu wydań na sektory,
 * z poświatą segmentów i płynną animacją wartości bez rekompozycji na klatkę.
 */
@Composable
fun ShiftSectorDonutChart(
    sectorCounts: Map<String, Int>,
    totalIssued: Int,
    modifier: Modifier = Modifier
) {
    val sectorOrder = remember {
        listOf(
            Triple("PATON", NeonPaton, "Paton"),
            Triple("B25", NeonB25, "B25"),
            Triple("B10", NeonB10, "B10"),
            Triple("WC", NeonWc, "WC"),
            Triple("ZOSTAJE", NeonZostaje, "Zostaje")
        )
    }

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

    val animatedFillState = animateFloatAsState(
        targetValue = 1f,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "donutReveal"
    )
    val animatedIssued by animateIntAsState(
        targetValue = totalIssued,
        animationSpec = tween(durationMillis = 360),
        label = "donutTotalIssued"
    )
    val activeSegments = remember(sectorCounts, totalIssued) {
        sectorOrder.mapNotNull { (key, color, _) ->
            val count = sectorCounts[key] ?: 0
            if (count > 0) key to Pair(color, count) else null
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .uhdGlassSurface(shape = RoundedCornerShape(14.dp), accentColor = NeonB25)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier.size(98.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokePx = 12.dp.toPx()
                val glowStrokePx = strokePx + 4.dp.toPx()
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
                val totalGap = if (activeSegments.size > 1) gapDegrees * activeSegments.size else 0f
                val availableAngle = (360f - totalGap).coerceAtLeast(0f) * animatedFillState.value

                activeSegments.forEach { (_, pair) ->
                    val (color, count) = pair
                    val sweep = (count.toFloat() / totalIssued.toFloat()) * availableAngle
                    if (sweep > 0.5f) {
                        drawArc(
                            color = color.copy(alpha = 0.22f),
                            startAngle = startAngle,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = glowStrokePx, cap = StrokeCap.Round)
                        )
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
                    text = "$animatedIssued",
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
