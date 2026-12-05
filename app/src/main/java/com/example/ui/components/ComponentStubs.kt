package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.LabelTemplateConfig
import com.example.data.PrintLabelDraft
import com.example.data.PrinterConnectionState
import com.example.data.PrinterStatusKind
import com.example.data.ZebraPrinterConfig
import com.example.data.ZebraPrinterProfile
import com.example.ui.theme.*
import com.example.viewmodel.AppViewModel

fun Modifier.uhdAmbientBackdrop(
    primaryGlow: Color = NeonB25,
    secondaryGlow: Color = NeonZostaje,
    tertiaryGlow: Color = NeonPaton
): Modifier = this.background(
    Brush.verticalGradient(
        colors = listOf(
            DarkBackground,
            DarkBackgroundElevated,
            DarkBackground
        )
    )
)

fun Modifier.uhdGlassSurface(
    shape: Shape = RoundedCornerShape(12.dp),
    accentColor: Color? = NeonB25,
    highlighted: Boolean = false,
    borderWidth: Dp = 1.dp
): Modifier {
    val effectiveAccent = accentColor ?: BorderDark
    return this
        .clip(shape)
        .background(SurfaceDark.copy(alpha = if (highlighted) 0.96f else 0.88f))
        .border(
            width = borderWidth,
            color = if (highlighted) effectiveAccent.copy(alpha = 0.65f) else if (accentColor != null) effectiveAccent.copy(alpha = 0.35f) else BorderDark,
            shape = shape
        )
}

fun Modifier.pulseLoading(
    isPulsing: Boolean = true,
    minScale: Float = 0.94f,
    maxScale: Float = 1.06f,
    durationMillis: Int = 1400
): Modifier = composed {
    if (!isPulsing) return@composed this
    val transition = rememberInfiniteTransition(label = "pulseLoading")
    val s by transition.animateFloat(
        initialValue = minScale,
        targetValue = maxScale,
        animationSpec = infiniteRepeatable(tween(durationMillis), RepeatMode.Reverse),
        label = "pulseScale"
    )
    this.scale(s)
}

fun Modifier.shimmerLoading(isLoading: Boolean = true): Modifier = composed {
    if (!isLoading) return@composed this
    val transition = rememberInfiniteTransition(label = "shimmerLoading")
    val alpha by transition.animateFloat(
        initialValue = 0.68f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(800, easing = LinearEasing), RepeatMode.Reverse),
        label = "shimmerAlpha"
    )
    this.alpha(alpha)
}

fun Modifier.pulseGlowBorder(
    isPulsing: Boolean = true,
    glowColor: Color = NeonB25,
    minWidth: Dp = 1.dp,
    maxWidth: Dp = 2.dp,
    shape: Shape = RoundedCornerShape(12.dp),
    color: Color = glowColor
): Modifier = composed {
    val width by animateDpAsState(
        targetValue = if (isPulsing) maxWidth else minWidth,
        animationSpec = tween(300),
        label = "pulseGlowWidth"
    )
    val effectiveColor = glowColor
    this.border(width, effectiveColor.copy(alpha = if (isPulsing) 0.72f else 0.45f), shape)
}

fun Modifier.tactilePressScale(
    interactionSource: MutableInteractionSource? = null,
    pressedScale: Float = 0.96f
): Modifier = composed {
    val isPressed = interactionSource?.collectIsPressedAsState()?.value ?: false
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = tween(90),
        label = "tactileScale"
    )
    this.scale(scale)
}

fun Modifier.opticalSweepSheen(
    enabled: Boolean = true,
    accentColor: Color = NeonB25,
    cycleDurationMillis: Int = 4500
): Modifier = composed {
    if (!enabled) return@composed this
    this
}

@Composable
fun HudReticleCornerOverlay(
    accentColor: Color = NeonB25,
    cornerLength: Dp = 16.dp,
    strokeWidth: Dp = 2.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val len = cornerLength.toPx()
        val stroke = strokeWidth.toPx()
        val w = size.width
        val h = size.height
        val c = accentColor.copy(alpha = 0.75f)
        // Top-Left
        drawLine(c, Offset(0f, 0f), Offset(len, 0f), stroke)
        drawLine(c, Offset(0f, 0f), Offset(0f, len), stroke)
        // Top-Right
        drawLine(c, Offset(w - len, 0f), Offset(w, 0f), stroke)
        drawLine(c, Offset(w, 0f), Offset(w, len), stroke)
        // Bottom-Left
        drawLine(c, Offset(0f, h - len), Offset(0f, h), stroke)
        drawLine(c, Offset(0f, h), Offset(len, h), stroke)
        // Bottom-Right
        drawLine(c, Offset(w - len, h), Offset(w, h), stroke)
        drawLine(c, Offset(w, h - len), Offset(w, h), stroke)
    }
}

@Composable
fun SectorRingGauge(
    progress: Float = 0f,
    accentColor: Color = NeonB25,
    centerLabel: String = "",
    size: Dp = 100.dp,
    strokeWidth: Dp = 8.dp,
    isComplete: Boolean = false,
    sectorCounts: Map<String, Int> = emptyMap(),
    totalIssued: Int = 0
) {
    val activeColor = if (isComplete) NeonZostaje else accentColor
    val clamped = progress.coerceIn(0f, 1f)
    Box(
        modifier = Modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val s = strokeWidth.toPx()
            val inset = s / 2f
            val arcSize = Size(this.size.width - s, this.size.height - s)
            drawArc(
                color = BorderDark,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = s, cap = StrokeCap.Round)
            )
            drawArc(
                color = activeColor,
                startAngle = -90f,
                sweepAngle = clamped * 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = s, cap = StrokeCap.Round)
            )
        }
        if (centerLabel.isNotBlank()) {
            Text(
                text = centerLabel,
                color = activeColor,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.25f).coerceIn(9f, 18f).sp
            )
        }
    }
}

@Composable
fun ShiftSectorDonutChart(
    sectorCounts: Map<String, Int> = emptyMap(),
    totalIssued: Int = 0,
    modifier: Modifier = Modifier
) {
    val sectorColors = mapOf(
        "PATON" to NeonPaton,
        "B25" to NeonB25,
        "B10" to NeonB10,
        "WC" to NeonWc
    )
    val total = sectorCounts.values.sum().coerceAtLeast(1)

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier.size(96.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = 14.dp.toPx()
                val inset = stroke / 2f
                val arcSize = Size(size.width - stroke, size.height - stroke)
                if (sectorCounts.values.sum() == 0) {
                    drawArc(
                        color = BorderDark,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = stroke)
                    )
                } else {
                    var startAngle = -90f
                    sectorCounts.forEach { (sec, cnt) ->
                        if (cnt > 0) {
                            val sweep = (cnt.toFloat() / total.toFloat()) * 360f
                            drawArc(
                                color = sectorColors[sec] ?: NeonZostaje,
                                startAngle = startAngle,
                                sweepAngle = sweep,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = stroke)
                            )
                            startAngle += sweep
                        }
                    }
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "$totalIssued",
                    color = TextPrimary,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp
                )
                Text("WYDANO", color = TextMuted, fontSize = 8.sp)
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("PATON", "B25", "B10", "WC").forEach { sec ->
                val count = sectorCounts[sec] ?: 0
                val col = sectorColors[sec] ?: NeonZostaje
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(modifier = Modifier.size(8.dp).background(col, CircleShape))
                        Text(sec, color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Text("$count szt.", color = col, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun ProcessingHUDIndicator(
    text: String = "Przetwarzanie...",
    detail: String = "",
    accentColor: Color = NeonB25
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .uhdGlassSurface(shape = RoundedCornerShape(12.dp), accentColor = accentColor, highlighted = true)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CircularProgressIndicator(
            color = accentColor,
            strokeWidth = 2.5.dp,
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text, color = accentColor, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            if (detail.isNotBlank()) {
                Text(detail, color = TextSecondary, fontSize = 10.5.sp)
            }
        }
    }
}

@Composable
fun ShimmerSkeletonCard(
    modifier: Modifier = Modifier,
    height: Dp = 80.dp
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceVariantDark)
            .border(1.dp, BorderDark, RoundedCornerShape(14.dp))
            .shimmerLoading(true)
    )
}

@Composable
fun CameraScannerView(
    isScanningActive: Boolean = true,
    scanMode: String = "BARCODE",
    scanDelayMs: Long = 1000L,
    feedbackColor: Color = NeonZostaje,
    feedbackTriggerKey: String? = null,
    feedbackLabel: String? = null,
    onDelayChanged: (Long) -> Unit = {},
    onBarcodeScanned: (String) -> Unit = {}
) {
    var collectorInput by remember { mutableStateOf("") }
    val borderColor by animateColorAsState(
        targetValue = if (feedbackTriggerKey != null) feedbackColor else NeonB25.copy(alpha = 0.55f),
        label = "scannerBorderColor"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .uhdGlassSurface(shape = RoundedCornerShape(14.dp), accentColor = borderColor, highlighted = isScanningActive)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.QrCodeScanner, contentDescription = "Czytnik kodów", tint = borderColor, modifier = Modifier.size(18.dp))
                Text(
                    if (isScanningActive) "TRYB CZYTNIKA AKTYWNY ($scanMode)" else "CZYTNIK WSTRZYMANY",
                    color = borderColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            if (!feedbackLabel.isNullOrBlank()) {
                Surface(color = feedbackColor.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                    Text(
                        feedbackLabel,
                        color = feedbackColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = collectorInput,
                onValueChange = { collectorInput = it.uppercase() },
                label = { Text("Skaner HID / wpisz kod E-Bramy lub AWB", fontSize = 11.sp) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    val clean = collectorInput.trim()
                    if (clean.isNotBlank()) {
                        onBarcodeScanned(clean)
                        collectorInput = ""
                    }
                }),
                modifier = Modifier
                    .weight(1f)
                    .testTag("camera_scanner_hid_input")
            )
            Button(
                onClick = {
                    val clean = collectorInput.trim()
                    if (clean.isNotBlank()) {
                        onBarcodeScanned(clean)
                        collectorInput = ""
                    }
                },
                enabled = collectorInput.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = borderColor, contentColor = DarkBackground),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("SKANUJ", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(400L to "0.4s", 1000L to "1.0s", 1800L to "1.8s").forEach { (ms, lbl) ->
                FilterChip(
                    selected = scanDelayMs == ms,
                    onClick = { onDelayChanged(ms) },
                    label = { Text("Opóźn. $lbl", fontSize = 10.sp) }
                )
            }
        }
    }
}

@Composable
fun AuditLogDialog(
    viewModel: AppViewModel? = null,
    onDismissRequest: () -> Unit = {},
    onDismiss: () -> Unit = onDismissRequest
) {
    val logs = viewModel?.auditLogs?.collectAsState()?.value.orEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("REJESTR AUDYTOWY (${logs.size})", color = NeonB25, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                if (viewModel != null && logs.isNotEmpty()) {
                    TextButton(onClick = { viewModel.clearAuditLogs() }) {
                        Text("WYCZYŚĆ", color = NeonError, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        text = {
            if (logs.isEmpty()) {
                Text("Brak zapisanych zdarzeń w tej sesji.", color = TextSecondary, fontSize = 12.sp)
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(logs) { log ->
                        Surface(
                            color = SurfaceVariantDark,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, BorderDark)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(8.dp)) {
                                Text("${log.timestamp} • ${log.type} • ${log.user}", color = NeonB25, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                Text(log.message, color = TextPrimary, fontSize = 11.5.sp)
                                if (log.details.isNotBlank()) {
                                    Text(log.details, color = TextMuted, fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("ZAMKNIJ", color = NeonB25, fontWeight = FontWeight.Bold) }
        }
    )
}

@Composable
fun LabelPrintEditorDialog(
    draft: PrintLabelDraft? = null,
    templates: List<LabelTemplateConfig> = emptyList(),
    printerConfig: ZebraPrinterConfig? = null,
    connectionState: PrinterConnectionState? = null,
    onUpdateDraft: (PrintLabelDraft) -> Unit = {},
    onApplyTemplate: (LabelTemplateConfig) -> Unit = {},
    onSaveTemplate: (String) -> Unit = {},
    onDeleteTemplate: (String) -> Unit = {},
    onOpenPrinterConfig: () -> Unit = {},
    onPrint: () -> Unit = {},
    onDismiss: () -> Unit = {}
) {
    val current = draft ?: PrintLabelDraft()
    var awb by remember(current.awb) { mutableStateOf(current.awb) }
    var sector by remember(current.sector) { mutableStateOf(current.sector) }
    var note by remember(current.note) { mutableStateOf(current.note) }
    var copies by remember(current.copies) { mutableStateOf(current.copies.toString()) }
    var newTplName by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = SurfaceDark,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, NeonB25.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("EDYTOR ETYKIET ZEBRA", color = NeonB25, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    IconButton(onClick = onOpenPrinterConfig, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.Settings, contentDescription = "Konfiguracja drukarki", tint = NeonB25)
                    }
                }

                Text(
                    "Drukarka: ${printerConfig?.ipAddress.orEmpty().ifBlank { "Nie skonfigurowano" }}:${printerConfig?.port ?: 9100} • ${connectionState?.message.orEmpty()}",
                    color = if (connectionState?.status == PrinterStatusKind.ERROR) NeonError else TextSecondary,
                    fontSize = 10.5.sp
                )

                if (templates.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        templates.take(3).forEach { tpl ->
                            FilterChip(
                                selected = current.templateId == tpl.id,
                                onClick = { onApplyTemplate(tpl) },
                                label = { Text(tpl.name, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = awb,
                    onValueChange = {
                        awb = it
                        onUpdateDraft(current.copy(awb = it))
                    },
                    label = { Text("Kod AWB / E-Brama", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = sector,
                        onValueChange = {
                            sector = it
                            onUpdateDraft(current.copy(sector = it))
                        },
                        label = { Text("Sektor / Strefa", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = copies,
                        onValueChange = {
                            copies = it
                            onUpdateDraft(current.copy(copies = it.toIntOrNull()?.coerceAtLeast(1) ?: 1))
                        },
                        label = { Text("Kopie", fontSize = 11.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(0.6f)
                    )
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = {
                        note = it
                        onUpdateDraft(current.copy(note = it))
                    },
                    label = { Text("Notatka na etykiecie", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newTplName,
                        onValueChange = { newTplName = it },
                        label = { Text("Nazwa nowego szablonu", fontSize = 10.5.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            if (newTplName.isNotBlank()) {
                                onSaveTemplate(newTplName.trim())
                                newTplName = ""
                            }
                        }
                    ) {
                        Text("ZAPISZ SZABLON", fontSize = 10.sp)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(onClick = onDismiss, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                        Text("ANULUJ", color = TextMuted)
                    }
                    Button(
                        onClick = onPrint,
                        colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje, contentColor = DarkBackground),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("DRUKUJ ZPL", fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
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
    val cfg = config ?: ZebraPrinterConfig()
    var ip by remember(cfg.ipAddress) { mutableStateOf(cfg.ipAddress) }
    var port by remember(cfg.port) { mutableStateOf(cfg.port.toString()) }
    var widthMm by remember(cfg.labelWidthMm) { mutableStateOf(cfg.labelWidthMm.toString()) }
    var heightMm by remember(cfg.labelHeightMm) { mutableStateOf(cfg.labelHeightMm.toString()) }
    var newProfName by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = SurfaceDark,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, NeonB25.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("KONFIGURACJA DRUKARKI ZEBRA ZPL", color = NeonB25, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                connectionState?.let { st ->
                    val col = when (st.status) {
                        PrinterStatusKind.ONLINE -> NeonZostaje
                        PrinterStatusKind.ERROR -> NeonError
                        else -> NeonB25
                    }
                    Text("${st.message} • ${st.details}", color = col, fontSize = 11.sp)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = ip,
                        onValueChange = { ip = it },
                        label = { Text("Adres IP *", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1.4f)
                    )
                    OutlinedTextField(
                        value = port,
                        onValueChange = { port = it },
                        label = { Text("Port", fontSize = 11.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(0.7f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = widthMm,
                        onValueChange = { widthMm = it },
                        label = { Text("Szer. (mm)", fontSize = 11.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = heightMm,
                        onValueChange = { heightMm = it },
                        label = { Text("Wys. (mm)", fontSize = 11.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (cfg.profiles.isNotEmpty()) {
                    Text("Zapisane profile:", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    cfg.profiles.forEach { prof ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectProfile(prof) }
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${prof.name} (${prof.ipAddress}:${prof.port})", color = TextPrimary, fontSize = 11.5.sp)
                            IconButton(onClick = { onDeleteProfile(prof.id) }, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Filled.Delete, contentDescription = "Usuń profil", tint = NeonError, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newProfName,
                        onValueChange = { newProfName = it },
                        label = { Text("Nazwa profilu", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = {
                            if (newProfName.isNotBlank() && ip.isNotBlank()) {
                                onAddProfile(newProfName.trim(), ip.trim(), port.toIntOrNull() ?: 9100)
                                newProfName = ""
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("DODAJ", fontSize = 10.sp)
                    }
                }

                val builtCfg = cfg.copy(
                    ipAddress = ip.trim(),
                    port = port.toIntOrNull() ?: 9100,
                    labelWidthMm = widthMm.toIntOrNull()?.coerceIn(30, 160) ?: 100,
                    labelHeightMm = heightMm.toIntOrNull()?.coerceIn(20, 220) ?: 150
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onTestConnection(builtCfg.ipAddress, builtCfg.port) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Text("TEST TCP", fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = { onPrintTestLabel(builtCfg) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Text("DRUK TEST", fontSize = 11.sp)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onDismiss, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                        Text("ZAMKNIJ", color = TextMuted)
                    }
                    Button(
                        onClick = { onSaveConfig(builtCfg); onDismiss() },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje, contentColor = DarkBackground),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Text("ZAPISZ", fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}
