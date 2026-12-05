package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.PrintLabelDraft
import com.example.data.PrinterConnectionState
import com.example.data.ZebraPrinterConfig
import com.example.data.ZebraPrinterProfile
import com.example.ui.theme.*
import com.example.viewmodel.AppViewModel

fun Modifier.uhdAmbientBackdrop(): Modifier = this.background(DarkBackground)

fun Modifier.uhdGlassSurface(
    shape: Shape = RoundedCornerShape(12.dp),
    accentColor: Color = NeonB25,
    highlighted: Boolean = false
): Modifier = this
    .clip(shape)
    .background(SurfaceDark.copy(alpha = if (highlighted) 0.95f else 0.85f))
    .border(1.dp, if (highlighted) accentColor.copy(alpha = 0.6f) else BorderDark, shape)

fun Modifier.pulseLoading(): Modifier = this
fun Modifier.shimmerLoading(): Modifier = this
fun Modifier.pulseGlowBorder(
    color: Color = NeonB25,
    shape: Shape = RoundedCornerShape(12.dp)
): Modifier = this.border(1.dp, color.copy(alpha = 0.5f), shape)

fun Modifier.tactilePressScale(): Modifier = this
fun Modifier.opticalSweepSheen(): Modifier = this

@Composable fun HudReticleCornerOverlay(
    accentColor: Color = NeonB25,
    cornerLength: Dp = 16.dp,
    strokeWidth: Dp = 2.dp,
    modifier: Modifier = Modifier
) {}

@Composable fun SectorRingGauge(
    progress: Float = 0f,
    accentColor: Color = NeonB25,
    centerLabel: String = "",
    size: Dp = 100.dp,
    strokeWidth: Dp = 8.dp,
    isComplete: Boolean = false,
    sectorCounts: Map<String, Int> = emptyMap(),
    totalIssued: Int = 0
) {}

@Composable fun ProcessingHUDIndicator(
    text: String = "Przetwarzanie...",
    detail: String = "",
    accentColor: Color = NeonB25
) {}

@Composable fun ShimmerSkeletonCard(
    modifier: Modifier = Modifier,
    height: Dp = 80.dp
) {}

@Composable fun CameraScannerView(
    isScanningActive: Boolean = true,
    scanMode: String = "BARCODE",
    scanDelayMs: Long = 1000L,
    feedbackColor: Color = NeonZostaje,
    feedbackTriggerKey: String? = null,
    feedbackLabel: String? = null,
    onDelayChanged: (Long) -> Unit = {},
    onBarcodeScanned: (String) -> Unit = {}
) {}

@Composable fun ShiftSectorDonutChart(
    sectorCounts: Map<String, Int> = emptyMap(),
    totalIssued: Int = 0,
    modifier: Modifier = Modifier
) {}

@Composable
fun GateSectionCard(
    title: String = "",
    subtitle: String = "",
    accent: Color = NeonB25,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            if (title.isNotBlank()) {
                Text(text = title, color = accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            if (subtitle.isNotBlank()) {
                Text(text = subtitle, color = TextMuted, fontSize = 11.sp, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp))
            }
            content()
        }
    }
}

@Composable
fun GateStatChip(label: String, count: Int, color: Color = NeonB25) {
    Surface(color = SurfaceVariantDark, shape = MaterialTheme.shapes.small) {
        Text(text = "$label: $count", modifier = Modifier.padding(8.dp), color = TextPrimary)
    }
}

@Composable
fun GateStatChip(label: String, value: String, color: Color = NeonB25) {
    Surface(color = SurfaceVariantDark, shape = MaterialTheme.shapes.small) {
        Text(text = "$label: $value", modifier = Modifier.padding(8.dp), color = TextPrimary)
    }
}

@Composable
fun GateStatusBadge(
    text: String = "",
    color: Color = NeonZostaje,
    isPulsing: Boolean = false,
    status: String = text
) {
    Surface(
        color = color.copy(alpha = 0.16f),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.5f))
    ) {
        Text(
            text = text.ifBlank { status },
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun GateContainerZoneBadge(alleyLabel: String = "", zone: String = alleyLabel) {
    val label = alleyLabel.ifBlank { zone }
    Surface(
        color = NeonB25.copy(alpha = 0.16f),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, NeonB25.copy(alpha = 0.5f))
    ) {
        Text(text = "STREFA: $label", color = NeonB25, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
    }
}

@Composable
fun GateCumulativeWeightBadge(weightSummary: Any? = null, weight: String = weightSummary?.toString().orEmpty()) {
    Surface(
        color = SurfaceVariantDark,
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(text = "WAGA: $weight", color = TextPrimary, fontSize = 10.sp, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
    }
}

@Composable
fun GateStagingAgeBadge(age: Any? = null) {
    val label = (age as? Any)?.toString() ?: ""
    Surface(
        color = SurfaceVariantDark,
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(text = label, color = TextMuted, fontSize = 10.sp, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
    }
}

@Composable fun GlobalAdrDiamondBadge() {
    Surface(
        color = AdrAmber.copy(alpha = 0.2f),
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(1.dp, AdrAmber)
    ) {
        Text(text = "ADR", color = AdrAmber, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp))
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
    Button(
        onClick = onClick,
        modifier = modifier,
        colors = ButtonDefaults.buttonColors(containerColor = if (selected) accent else SurfaceInput)
    ) {
        Text(text = if (label.isNotBlank()) label else text, color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun GateTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    testTagName: String = "",
    placeholder: String = "",
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 11.sp) },
        placeholder = if (placeholder.isNotBlank()) { { Text(placeholder, fontSize = 11.sp) } } else null,
        singleLine = singleLine,
        modifier = if (testTagName.isNotBlank()) modifier.testTag(testTagName) else modifier
    )
}

@Composable
fun AuditLogDialog(
    viewModel: AppViewModel? = null,
    onDismissRequest: () -> Unit = {},
    onDismiss: () -> Unit = onDismissRequest
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = { TextButton(onClick = onDismissRequest) { Text("ZAMKNIJ") } },
        title = { Text("REJESTR AUDYTOWY", color = NeonB25, fontWeight = FontWeight.Bold) },
        text = { Text("Logi audytowe zdarzeń magazynowych.", color = TextPrimary) }
    )
}

@Composable
fun LabelPrintEditorDialog(
    draft: PrintLabelDraft? = null,
    templates: List<Any> = emptyList(),
    printerConfig: ZebraPrinterConfig? = null,
    connectionState: PrinterConnectionState? = null,
    onUpdateDraft: (PrintLabelDraft) -> Unit = {},
    onApplyTemplate: (Any) -> Unit = {},
    onSaveTemplate: (String) -> Unit = {},
    onDeleteTemplate: (String) -> Unit = {},
    onOpenPrinterConfig: () -> Unit = {},
    onPrint: () -> Unit = {},
    onDismiss: () -> Unit = {}
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onPrint) { Text("DRUKUJ") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("ANULUJ") } },
        title = { Text("EDYTOR ETYKIET ZEBRA", color = NeonB25, fontWeight = FontWeight.Bold) },
        text = { Text("Konfiguracja i podgląd wydruku etykiety ZPL.", color = TextPrimary) }
    )
}

@Composable
fun ZebraPrinterConfigDialog(
    config: ZebraPrinterConfig? = null,
    connectionState: PrinterConnectionState? = null,
    onDismiss: () -> Unit = {},
    onSaveConfig: (ZebraPrinterConfig) -> Unit = {},
    onAddProfile: (String, String, Int) -> Unit = { _, _, _ -> },
    onSelectProfile: (ZebraPrinterProfile) -> Unit = {},
    onDeleteProfile: (String) -> Unit = {},
    onTestConnection: (String, Int) -> Unit = { _, _ -> },
    onPrintTestLabel: (ZebraPrinterConfig) -> Unit = {}
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("ZAMKNIJ") } },
        title = { Text("USTAWIENIA DRUKARKI ZEBRA", color = NeonB25, fontWeight = FontWeight.Bold) },
        text = { Text("Zarządzanie profilami IP/Port drukarek Zebra.", color = TextPrimary) }
    )
}

@Composable
fun ImportTab(viewModel: AppViewModel? = null) {
    Box(modifier = Modifier.fillMaxSize()) {
        Text("IMPORT DANYCH", color = TextPrimary, modifier = Modifier.padding(16.dp))
    }
}
