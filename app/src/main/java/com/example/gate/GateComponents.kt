package com.example.gate

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class GateScannerStatus { OK, DUPLICATE, ERROR }

data class GateScannerFeedback(
    val code: String = "",
    val status: GateScannerStatus = GateScannerStatus.OK,
    val message: String = "",
    val progressLabel: String = ""
)

fun formatGateDateTime(timestamp: Long): String {
    return SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.forLanguageTag("pl-PL")).format(Date(timestamp))
}

fun formatGateTimeShort(timestamp: Long): String {
    return SimpleDateFormat("HH:mm:ss", Locale.forLanguageTag("pl-PL")).format(Date(timestamp))
}

@Composable
fun GateSectionCard(
    title: String = "",
    subtitle: String = "",
    accent: Color = NeonB25,
    modifier: Modifier = Modifier,
    headerAction: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.42f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            if (title.isNotBlank() || headerAction != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        if (title.isNotBlank()) {
                            Text(
                                text = title,
                                color = accent,
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp
                            )
                        }
                        if (subtitle.isNotBlank()) {
                            Text(
                                text = subtitle,
                                color = TextMuted,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    }
                    if (headerAction != null) {
                        Spacer(Modifier.width(8.dp))
                        headerAction()
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            content()
        }
    }
}

@Composable
fun GateStatusBadge(
    text: String = "",
    color: Color = NeonZostaje,
    isPulsing: Boolean = false,
    modifier: Modifier = Modifier,
    status: String = text
) {
    val label = text.ifBlank { status }
    val pulseAlpha = if (isPulsing) {
        val transition = rememberInfiniteTransition(label = "gateBadgePulse")
        val a by transition.animateFloat(
            initialValue = 0.55f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
            label = "gateBadgeAlpha"
        )
        a
    } else 1f

    Surface(
        modifier = modifier.alpha(pulseAlpha),
        color = color.copy(alpha = 0.16f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.55f))
    ) {
        Text(
            text = label,
            color = color,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun GateContainerZoneBadge(
    alleyLabel: String = "",
    zone: String = alleyLabel
) {
    val label = alleyLabel.ifBlank { zone }.ifBlank { "BRAK STREFY" }
    Surface(
        color = NeonB25.copy(alpha = 0.16f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, NeonB25.copy(alpha = 0.52f))
    ) {
        Text(
            text = "STREFA: $label",
            color = NeonB25,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun GateCumulativeWeightBadge(
    weightSummary: GateDeliveryWeightSummary? = null,
    weight: String = ""
) {
    val label = when {
        weightSummary?.effectiveTotalWeightKg != null ->
            "WAGA: ${formatGateWeightKg(weightSummary.effectiveTotalWeightKg!!)} kg"
        weight.isNotBlank() -> "WAGA: $weight"
        else -> "WAGA: —"
    }
    val highlight = if (weightSummary?.weightDifferenceKg != null && kotlin.math.abs(weightSummary.weightDifferenceKg) > 1.0) {
        NeonWc
    } else {
        TextSecondary
    }
    Surface(
        color = SurfaceVariantDark,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, highlight.copy(alpha = 0.45f))
    ) {
        Text(
            text = label,
            color = highlight,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun GateStagingAgeBadge(age: GateStagingAgeInfo? = null) {
    if (age == null || age.label.isBlank()) return
    val color = when (age.severity) {
        GateStagingAgeSeverity.OVERDUE -> NeonError
        GateStagingAgeSeverity.WARNING -> NeonWc
        GateStagingAgeSeverity.NORMAL -> NeonZostaje
    }
    Surface(
        color = color.copy(alpha = 0.15f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.5f))
    ) {
        Text(
            text = age.label,
            color = color,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun GlobalAdrDiamondBadge(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.defaultMinSize(minWidth = 24.dp, minHeight = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val diamond = Path().apply {
                moveTo(w / 2f, 2f)
                lineTo(w - 2f, h / 2f)
                lineTo(w / 2f, h - 2f)
                lineTo(2f, h / 2f)
                close()
            }
            drawPath(diamond, color = Color(0xFFFF6D00).copy(alpha = 0.25f), style = Fill)
            drawPath(diamond, color = Color(0xFFFF9100), style = Stroke(width = 2.2f))
        }
        Text(
            text = "ADR",
            color = Color(0xFFFFAB40),
            fontSize = 7.5.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}

@Composable
fun GateChoiceButton(
    label: String = "",
    selected: Boolean = false,
    modifier: Modifier = Modifier,
    accent: Color = NeonB25,
    text: String = label,
    onClick: () -> Unit
) {
    val display = if (label.isNotBlank()) label else text
    val bg by animateColorAsState(
        targetValue = if (selected) accent.copy(alpha = 0.24f) else SurfaceInput,
        label = "gateChoiceBg"
    )
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (selected) accent else BorderDark),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = bg,
            contentColor = if (selected) accent else TextSecondary
        ),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = display,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun GateTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    testTagName: String = ""
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        placeholder = if (placeholder.isNotBlank()) {
            { Text(placeholder, fontSize = 11.sp, color = TextMuted) }
        } else null,
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 2,
        maxLines = if (singleLine) 1 else 4,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = RoundedCornerShape(10.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = NeonB25,
            unfocusedBorderColor = BorderDark,
            focusedContainerColor = SurfaceInput,
            unfocusedContainerColor = SurfaceInput,
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary
        ),
        modifier = modifier
            .fillMaxWidth()
            .then(if (testTagName.isNotBlank()) Modifier.testTag(testTagName) else Modifier)
    )
}
