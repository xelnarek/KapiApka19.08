package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.LabelBarcodeType
import com.example.data.LabelLayoutStyle
import com.example.data.PrintLabelDraft
import com.example.data.PrinterConnectionState
import com.example.data.PrinterStatusKind
import com.example.data.ZebraPrinterConfig
import com.example.data.ZebraPrinterProfile
import com.example.service.BarcodeSymbology
import com.example.ui.theme.*
import java.util.Locale

private val ThermalPaperWhite = Color(0xFFFDFEFE)
private val ThermalInkBlack = Color(0xFF0A0D14)
private val ThermalInkMuted = Color(0xFF475569)

/**
 * Podgląd etykiety termicznej Zebra (100×150 / 100×100 / 100×50 mm, 203/300 DPI)
 * renderowany na żywo w wiernych proporcjach etykiety ZPL II.
 */
@Composable
fun LabelCanvasPreview(
    draft: PrintLabelDraft,
    printerConfig: ZebraPrinterConfig = ZebraPrinterConfig(),
    modifier: Modifier = Modifier,
    serialIterationIndex: Int = 0,
    onClick: (() -> Unit)? = null
) {
    if (draft.isCustomBlockMode) {
        CustomDesignLabelPreview(
            draft = draft,
            printerConfig = printerConfig,
            serialIterationIndex = serialIterationIndex,
            onClick = onClick,
            modifier = modifier
        )
        return
    }
    val displayAwb = draft.awb.ifBlank { "BRAK-AWB" }
    val displaySector = draft.sector.ifBlank { "BRAK" }
    val displayHeader = draft.headerText.ifBlank { "KAPIKLUSKA WMS" }
    val displayCarrier = draft.carrier.ifBlank { "KURIER" }
    val safeColliTotal = draft.colliTotal.coerceAtLeast(1)
    val safeColliIndex = draft.colliIndex.coerceIn(1, safeColliTotal)
    val colliText = if (draft.printAllMultiColliSeries && safeColliTotal > 1) {
        "$safeColliIndex/$safeColliTotal szt. (seria $safeColliTotal)"
    } else {
        "$safeColliIndex/$safeColliTotal szt."
    }
    val weightText = draft.weightKg?.let { String.format(Locale.US, "%.1f kg", it) } ?: "—"
    val showBarcode = draft.barcodeType == LabelBarcodeType.CODE128 ||
        draft.barcodeType == LabelBarcodeType.BOTH ||
        draft.barcodeType == LabelBarcodeType.CODE128_DATA_MATRIX
    val showQr = draft.barcodeType == LabelBarcodeType.QR || draft.barcodeType == LabelBarcodeType.BOTH
    val showDataMatrix = draft.barcodeType == LabelBarcodeType.DATA_MATRIX || draft.barcodeType == LabelBarcodeType.CODE128_DATA_MATRIX
    val show2D = showQr || showDataMatrix
    val twoDSymbology = if (showDataMatrix) BarcodeSymbology.DATA_MATRIX else BarcodeSymbology.QR_CODE
    val hasPriorityOrFragile = draft.isPriority || draft.isFragile
    val hasDateOrRef = draft.showTimestamp || draft.referenceCode.isNotBlank()
    val displayDateTime = draft.timestamp.ifBlank { "TERAZ" }

    val aspectRatio = (printerConfig.labelWidthMm.toFloat() / printerConfig.labelHeightMm.coerceAtLeast(40).toFloat())
        .coerceIn(0.55f, 2.2f)
    val isCompactHeight = printerConfig.labelHeightMm <= 105
    val isUltraCompact = printerConfig.labelHeightMm <= 65

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio)
            .then(
                if (onClick != null) {
                    Modifier.clickable { onClick() }
                } else {
                    Modifier
                }
            ),
        color = ThermalPaperWhite,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.5.dp, BorderDark),
        shadowElevation = 8.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (isUltraCompact) 5.dp else 7.dp)
        ) {
            // Znaczniki rejestracji głowicy termicznej w narożnikach i oderwania papieru
            Canvas(modifier = Modifier.fillMaxSize()) {
                val mark = 8.dp.toPx()
                val stroke = 1.5.dp.toPx()
                // Lewy górny
                drawLine(ThermalInkMuted, Offset(0f, 0f), Offset(mark, 0f), stroke)
                drawLine(ThermalInkMuted, Offset(0f, 0f), Offset(0f, mark), stroke)
                // Prawy górny
                drawLine(ThermalInkMuted, Offset(size.width, 0f), Offset(size.width - mark, 0f), stroke)
                drawLine(ThermalInkMuted, Offset(size.width, 0f), Offset(size.width, mark), stroke)
                // Lewy dolny
                drawLine(ThermalInkMuted, Offset(0f, size.height), Offset(mark, size.height), stroke)
                drawLine(ThermalInkMuted, Offset(0f, size.height), Offset(0f, size.height - mark), stroke)
                // Prawy dolny
                drawLine(ThermalInkMuted, Offset(size.width, size.height), Offset(size.width - mark, size.height), stroke)
                drawLine(ThermalInkMuted, Offset(size.width, size.height), Offset(size.width, size.height - mark), stroke)
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(2.dp)
                    .border(1.5.dp, ThermalInkBlack, RoundedCornerShape(2.dp))
                    .padding(if (isUltraCompact) 5.dp else 8.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Górna sekcja: Nagłówek + Przewoźnik + Ostrzeżenia + Sektor + AWB + Code128
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = displayHeader,
                                color = ThermalInkBlack,
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = if (isUltraCompact) 8.5.sp else 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (draft.showCarrierBadge) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .background(ThermalInkBlack, RoundedCornerShape(2.dp))
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = displayCarrier,
                                        color = ThermalPaperWhite,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = if (isUltraCompact) 8.sp else 9.5.sp
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(if (isUltraCompact) 2.dp else 4.dp))
                        HorizontalDivider(thickness = 1.dp, color = ThermalInkBlack)
                        Spacer(modifier = Modifier.height(if (isUltraCompact) 2.dp else 5.dp))

                        // Opcjonalna belka ostrzegawcza (PRIORYTET / OSTROŻNIE SZKŁO) z paskami zebra
                        if (hasPriorityOrFragile) {
                            val stripLabel = buildList {
                                if (draft.isPriority) add("!!! PRIORYTET !!!")
                                if (draft.isFragile) add("OSTROŻNIE SZKŁO")
                            }.joinToString(" • ")

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(if (isUltraCompact) 16.dp else 20.dp)
                                    .border(1.dp, ThermalInkBlack),
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val stripeW = 6.dp.toPx()
                                    var x = -size.height
                                    while (x < size.width + size.height) {
                                        val path = Path().apply {
                                            moveTo(x, size.height)
                                            lineTo(x + stripeW, size.height)
                                            lineTo(x + stripeW + size.height, 0f)
                                            lineTo(x + size.height, 0f)
                                            close()
                                        }
                                        drawPath(path, color = ThermalInkBlack.copy(alpha = 0.16f))
                                        x += stripeW * 2.2f
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .background(ThermalInkBlack)
                                        .padding(horizontal = 8.dp, vertical = 1.dp)
                                ) {
                                    Text(
                                        text = stripLabel,
                                        color = ThermalPaperWhite,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = if (isUltraCompact) 7.sp else 8.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(if (isUltraCompact) 2.dp else 5.dp))
                        }

                        // Odwrócony blok Sektora dostosowany do wybranego stylu układu
                        if (draft.showSectorBanner) {
                            val bannerVerticalPad = when {
                                isUltraCompact -> 3.dp
                                draft.layoutStyle == LabelLayoutStyle.EXPRESS_BOLD -> 11.dp
                                draft.layoutStyle == LabelLayoutStyle.PALLET_FULL -> 6.dp
                                else -> 8.dp
                            }
                            val bannerFontSize = when {
                                isUltraCompact -> if (displaySector.length <= 6) 17.sp else 13.sp
                                draft.layoutStyle == LabelLayoutStyle.EXPRESS_BOLD -> if (displaySector.length <= 5) 33.sp else 23.sp
                                else -> if (displaySector.length <= 6) 27.sp else 19.sp
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(ThermalInkBlack)
                                    .padding(vertical = bannerVerticalPad, horizontal = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = displaySector,
                                    color = ThermalPaperWhite,
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = bannerFontSize,
                                    letterSpacing = 1.2.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.height(if (isUltraCompact) 3.dp else 6.dp))
                        }

                        // Numer AWB + Code 128 na Canvas
                        if (!isUltraCompact) {
                            Text(
                                text = "NUMER PRZESYŁKI AWB",
                                color = ThermalInkMuted,
                                fontSize = 7.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.5.sp
                            )
                        }
                        Text(
                            text = displayAwb,
                            color = ThermalInkBlack,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = when {
                                isUltraCompact -> 11.sp
                                displayAwb.length > 16 -> 12.sp
                                else -> 14.5.sp
                            },
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (showBarcode) {
                            Spacer(modifier = Modifier.height(if (isUltraCompact) 2.dp else 4.dp))
                            StandardBarcodeCanvas(
                                symbology = BarcodeSymbology.CODE_128,
                                value = displayAwb,
                                showHumanText = false,
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else if (isUltraCompact && show2D) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                StandardBarcodeCanvas(
                                    symbology = twoDSymbology,
                                    value = displayAwb,
                                    showHumanText = false,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                    }

                    // Środkowa siatka Colli / Waga + kod 2D (QR / Data Matrix) + Data i godzina / Zlecenie
                    if (!isUltraCompact) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            HorizontalDivider(thickness = 1.dp, color = ThermalInkBlack)

                            val hasLeftBoxes = draft.showColliBox || draft.showWeightBox
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = if (hasLeftBoxes) Arrangement.spacedBy(8.dp) else Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (hasLeftBoxes) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (draft.showColliBox) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .border(1.dp, ThermalInkBlack)
                                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                                            ) {
                                                Text("COLLI (SZT.)", color = ThermalInkMuted, fontSize = 6.5.sp, fontWeight = FontWeight.Bold)
                                                Text(colliText, color = ThermalInkBlack, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 10.5.sp, maxLines = 1)
                                            }
                                        }
                                        if (draft.showWeightBox) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .border(1.dp, ThermalInkBlack)
                                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                                            ) {
                                                Text("WAGA BRUTTO", color = ThermalInkMuted, fontSize = 6.5.sp, fontWeight = FontWeight.Bold)
                                                Text(weightText, color = ThermalInkBlack, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 10.5.sp, maxLines = 1)
                                            }
                                        }
                                    }
                                }

                                if (show2D) {
                                    StandardBarcodeCanvas(
                                        symbology = twoDSymbology,
                                        value = displayAwb,
                                        showHumanText = false,
                                        modifier = Modifier.size(if (isCompactHeight) 52.dp else 64.dp)
                                    )
                                }
                            }

                            if (hasDateOrRef) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    if (draft.showTimestamp) {
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .border(1.dp, ThermalInkBlack)
                                                .padding(horizontal = 5.dp, vertical = 2.5.dp)
                                        ) {
                                            Text("DATA I GODZINA", color = ThermalInkMuted, fontSize = 6.sp, fontWeight = FontWeight.Bold)
                                            Text(
                                                text = displayDateTime,
                                                color = ThermalInkBlack,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 9.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (draft.referenceCode.isNotBlank()) {
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .border(1.dp, ThermalInkBlack)
                                                .padding(horizontal = 5.dp, vertical = 2.5.dp)
                                        ) {
                                            Text("ZLECENIE / REF", color = ThermalInkMuted, fontSize = 6.sp, fontWeight = FontWeight.Bold)
                                            Text(
                                                text = draft.referenceCode,
                                                color = ThermalInkBlack,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 9.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Stopka z notatką, operatorem, formatem i znacznikiem czasu
                    Column {
                        HorizontalDivider(thickness = 1.dp, color = ThermalInkBlack)
                        Spacer(modifier = Modifier.height(if (isUltraCompact) 2.dp else 4.dp))
                        Text(
                            text = when {
                                isUltraCompact && draft.showTimestamp && draft.note.isNotBlank() -> "${draft.note} • $displayDateTime"
                                isUltraCompact && draft.showTimestamp -> "DATA: $displayDateTime • OP: ${draft.operatorName}"
                                draft.note.isNotBlank() -> "UWAGI: ${draft.note}"
                                else -> "ETYKIETA SEKTOROWA • ${printerConfig.labelWidthMm}×${printerConfig.labelHeightMm} MM • ${printerConfig.dpi} DPI"
                            },
                            color = ThermalInkBlack,
                            fontWeight = FontWeight.Bold,
                            fontSize = if (isUltraCompact) 7.sp else 8.sp,
                            maxLines = if (isUltraCompact) 1 else 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (draft.showTimestamp && !isUltraCompact) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "OP: ${draft.operatorName}",
                                    color = ThermalInkMuted,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 7.sp
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (printerConfig.invertOrientation) {
                                        Text(
                                            text = "180°",
                                            color = ThermalPaperWhite,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 6.5.sp,
                                            modifier = Modifier
                                                .background(ThermalInkBlack, RoundedCornerShape(2.dp))
                                                .padding(horizontal = 3.dp, vertical = 0.5.dp)
                                        )
                                    }
                                    Text(
                                        text = "${printerConfig.labelWidthMm}×${printerConfig.labelHeightMm}MM • ${printerConfig.dpi}DPI",
                                        color = ThermalInkMuted,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 7.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (onClick != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(ThermalInkBlack.copy(alpha = 0.78f))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(Icons.Filled.ZoomIn, contentDescription = "Powiększ podgląd", tint = ThermalPaperWhite, modifier = Modifier.size(11.dp))
                        Text("POWIĘKSZ", color = ThermalPaperWhite, fontSize = 7.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private data class LabelSizePreset(
    val title: String,
    val widthMm: Int,
    val heightMm: Int
)

private val labelSizePresets = listOf(
    LabelSizePreset("100×150 mm", 100, 150),
    LabelSizePreset("100×100 mm", 100, 100),
    LabelSizePreset("100×50 mm", 100, 50)
)

/**
 * Okno konfiguracji drukarki Zebra ZM600 (TCP/IP port 9100, rozmiar rolki, 203/300 DPI, kalibracja ZPL, test ~HS).
 */
@Composable
fun ZebraPrinterConfigDialog(
    config: ZebraPrinterConfig,
    connectionState: PrinterConnectionState,
    onDismiss: () -> Unit,
    onSaveConfig: (ZebraPrinterConfig) -> Unit,
    onAddProfile: (String, String, Int) -> Unit,
    onSelectProfile: (ZebraPrinterProfile) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onTestConnection: (String, Int) -> Unit,
    onPrintTestLabel: (ZebraPrinterConfig) -> Unit
) {
    var printerName by remember(config.printerName) { mutableStateOf(config.printerName) }
    var ipAddress by remember(config.ipAddress) { mutableStateOf(config.ipAddress) }
    var portText by remember(config.port) { mutableStateOf(config.port.toString()) }
    var labelWidthMm by remember(config.labelWidthMm) { mutableIntStateOf(config.labelWidthMm) }
    var labelHeightMm by remember(config.labelHeightMm) { mutableIntStateOf(config.labelHeightMm) }
    var dpi by remember(config.dpi) { mutableIntStateOf(config.dpi) }
    var darkness by remember(config.darkness) { mutableIntStateOf(config.darkness) }
    var printSpeed by remember(config.printSpeed) { mutableIntStateOf(config.printSpeed) }
    var offsetX by remember(config.offsetX) { mutableStateOf(config.offsetX.toString()) }
    var offsetY by remember(config.offsetY) { mutableStateOf(config.offsetY.toString()) }
    var invertOrientation by remember(config.invertOrientation) { mutableStateOf(config.invertOrientation) }
    var useUtf8Polish by remember(config.useUtf8Polish) { mutableStateOf(config.useUtf8Polish) }

    fun currentConfigSnapshot(): ZebraPrinterConfig {
        return config.copy(
            printerName = printerName.trim().ifBlank { "Zebra ZM600" },
            ipAddress = ipAddress.trim(),
            port = portText.toIntOrNull()?.coerceIn(1, 65535) ?: 9100,
            labelWidthMm = labelWidthMm.coerceIn(40, 168),
            labelHeightMm = labelHeightMm.coerceIn(40, 300),
            dpi = if (dpi >= 300) 300 else 203,
            darkness = darkness.coerceIn(0, 30),
            printSpeed = printSpeed.coerceIn(2, 6),
            offsetX = offsetX.toIntOrNull()?.coerceIn(-150, 150) ?: 0,
            offsetY = offsetY.toIntOrNull()?.coerceIn(-150, 150) ?: 0,
            invertOrientation = invertOrientation,
            useUtf8Polish = useUtf8Polish
        )
    }

    val statusColor by animateColorAsState(
        targetValue = when (connectionState.status) {
            PrinterStatusKind.ONLINE -> NeonZostaje
            PrinterStatusKind.CHECKING, PrinterStatusKind.PRINTING -> NeonWc
            PrinterStatusKind.ERROR -> NeonError
            PrinterStatusKind.IDLE -> NeonB25
        },
        label = "printerStatusColor"
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 580.dp)
                .heightIn(max = 790.dp),
            shape = RoundedCornerShape(18.dp),
            color = SurfaceDark,
            border = BorderStroke(1.2.dp, NeonB25.copy(alpha = 0.55f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Router, contentDescription = null, tint = NeonB25, modifier = Modifier.size(22.dp))
                        Column {
                            Text(
                                text = "DRUKARKA ZEBRA ZM600",
                                color = TextPrimary,
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Text(
                                text = "TCP/IP Port 9100 • Rolka ${labelWidthMm}×${labelHeightMm} mm (${dpi} DPI)",
                                color = TextSecondary,
                                fontSize = 10.sp
                            )
                        }
                    }

                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "Zamknij", tint = TextSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Banner statusu połączenia
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(statusColor.copy(alpha = 0.14f))
                        .border(1.dp, statusColor.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (connectionState.status == PrinterStatusKind.CHECKING || connectionState.status == PrinterStatusKind.PRINTING) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = statusColor, strokeWidth = 2.dp)
                    } else {
                        Box(modifier = Modifier.size(10.dp).background(statusColor, CircleShape))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(connectionState.message, color = statusColor, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                        if (connectionState.details.isNotBlank()) {
                            Text(connectionState.details, color = TextSecondary, fontSize = 10.sp, lineHeight = 13.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Zapisane profile drukarek
                    if (config.profiles.isNotEmpty()) {
                        Text("ZAPISANE DRUKARKI", color = NeonB25, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            config.profiles.forEach { profile ->
                                val isSelected = profile.id == config.activeProfileId
                                Row(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isSelected) NeonB25.copy(alpha = 0.18f) else SurfaceInput)
                                        .border(1.dp, if (isSelected) NeonB25 else BorderDark, RoundedCornerShape(10.dp))
                                        .clickable {
                                            onSelectProfile(profile)
                                            printerName = profile.name
                                            ipAddress = profile.ipAddress
                                            portText = profile.port.toString()
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Column {
                                        Text(profile.name, color = if (isSelected) NeonB25 else TextPrimary, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = if (profile.ipAddress.isNotBlank()) "${profile.ipAddress}:${profile.port}" else "Brak IP",
                                            color = TextSecondary,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 9.sp
                                        )
                                    }
                                    if (config.profiles.size > 1) {
                                        IconButton(
                                            onClick = { onDeleteProfile(profile.id) },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Usuń profil", tint = NeonError, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = printerName,
                        onValueChange = { printerName = it },
                        label = { Text("Nazwa stanowiska / drukarki", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedBorderColor = NeonB25,
                            unfocusedBorderColor = BorderDark,
                            focusedContainerColor = SurfaceInput,
                            unfocusedContainerColor = SurfaceInput
                        )
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = ipAddress,
                            onValueChange = { ipAddress = it.trim() },
                            label = { Text("Adres IP (Wi-Fi/LAN)", fontSize = 11.sp) },
                            placeholder = { Text("np. 192.168.1.150", color = TextMuted, fontSize = 11.sp) },
                            singleLine = true,
                            textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 13.sp, color = TextPrimary),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            modifier = Modifier.weight(1.7f).testTag("zebra_ip_input"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                focusedBorderColor = NeonB25,
                                unfocusedBorderColor = BorderDark,
                                focusedContainerColor = SurfaceInput,
                                unfocusedContainerColor = SurfaceInput
                            )
                        )

                        OutlinedTextField(
                            value = portText,
                            onValueChange = { portText = it.filter { ch -> ch.isDigit() }.take(5) },
                            label = { Text("Port TCP", fontSize = 11.sp) },
                            singleLine = true,
                            textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 13.sp, color = TextPrimary),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(0.9f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                focusedBorderColor = NeonB25,
                                unfocusedBorderColor = BorderDark,
                                focusedContainerColor = SurfaceInput,
                                unfocusedContainerColor = SurfaceInput
                            )
                        )
                    }

                    // Wymiary rolki & Głowica DPI
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceInput)
                            .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("FORMAT ROLKI & GŁOWICA DRUKUJĄCA", color = NeonB25, fontSize = 10.sp, fontWeight = FontWeight.Bold)

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            labelSizePresets.forEach { preset ->
                                val sel = labelWidthMm == preset.widthMm && labelHeightMm == preset.heightMm
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (sel) NeonZostaje.copy(alpha = 0.2f) else SurfaceDark)
                                        .border(1.dp, if (sel) NeonZostaje else BorderDark, RoundedCornerShape(8.dp))
                                        .clickable {
                                            labelWidthMm = preset.widthMm
                                            labelHeightMm = preset.heightMm
                                        }
                                        .padding(horizontal = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = preset.title,
                                        color = if (sel) NeonZostaje else TextSecondary,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(203 to "203 DPI (8 dpmm)", 300 to "300 DPI (12 dpmm)").forEach { (dpiVal, dpiLabel) ->
                                val sel = dpi == dpiVal
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (sel) NeonB25.copy(alpha = 0.2f) else SurfaceDark)
                                        .border(1.dp, if (sel) NeonB25 else BorderDark, RoundedCornerShape(8.dp))
                                        .clickable { dpi = dpiVal }
                                        .padding(horizontal = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = dpiLabel,
                                        color = if (sel) NeonB25 else TextSecondary,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    // Parametry głowicy ZPL
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceInput)
                            .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("KALIBRACJA ZPL II (${labelWidthMm}×${labelHeightMm} MM • ${dpi} DPI)", color = NeonB25, fontSize = 10.sp, fontWeight = FontWeight.Bold)

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Ciemność głowicy (~SD): $darkness", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            Text("Prędkość (^PR): ${printSpeed} ips", color = NeonB25, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }

                        Slider(
                            value = darkness.toFloat(),
                            onValueChange = { darkness = it.toInt() },
                            valueRange = 5f..30f,
                            colors = SliderDefaults.colors(thumbColor = NeonB25, activeTrackColor = NeonB25)
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(2, 3, 4, 5, 6).forEach { spd ->
                                val sel = printSpeed == spd
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (sel) NeonB25.copy(alpha = 0.2f) else SurfaceDark)
                                        .border(1.dp, if (sel) NeonB25 else BorderDark, RoundedCornerShape(8.dp))
                                        .clickable { printSpeed = spd },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("${spd} ips", color = if (sel) NeonB25 else TextSecondary, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = offsetX,
                                onValueChange = { offsetX = it },
                                label = { Text("Przesunięcie X (dots)", fontSize = 10.5.sp) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary,
                                    focusedBorderColor = NeonB25,
                                    unfocusedBorderColor = BorderDark
                                )
                            )
                            OutlinedTextField(
                                value = offsetY,
                                onValueChange = { offsetY = it },
                                label = { Text("Przesunięcie Y (dots)", fontSize = 10.5.sp) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary,
                                    focusedBorderColor = NeonB25,
                                    unfocusedBorderColor = BorderDark
                                )
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clickable { invertOrientation = !invertOrientation },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = null, tint = NeonWc, modifier = Modifier.size(16.dp))
                                Column {
                                    Text("Obrót etykiety 180° (^POI)", color = TextPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                    Text("Przydatne przy odwrotnym nawinięciu rolki", color = TextSecondary, fontSize = 9.5.sp)
                                }
                            }
                            Switch(
                                checked = invertOrientation,
                                onCheckedChange = { invertOrientation = it },
                                colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF041710), checkedTrackColor = NeonWc)
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clickable { useUtf8Polish = !useUtf8Polish },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Polskie znaki UTF-8 (^CI28)", color = TextPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                Text("Wyłącz, jeśli starsze firmware ZM600 drukuje krzaczki", color = TextSecondary, fontSize = 9.5.sp)
                            }
                            Switch(
                                checked = useUtf8Polish,
                                onCheckedChange = { useUtf8Polish = it },
                                colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF041710), checkedTrackColor = NeonZostaje)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Przyciski diagnostyki i zapisu (48dp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val snap = currentConfigSnapshot()
                            onSaveConfig(snap)
                            onTestConnection(snap.ipAddress, snap.port)
                        },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("zebra_test_connection_button"),
                        border = BorderStroke(1.dp, NeonB25),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Icon(Icons.Filled.NetworkCheck, contentDescription = null, tint = NeonB25, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("TEST ~HS", color = NeonB25, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = {
                            val snap = currentConfigSnapshot()
                            onSaveConfig(snap)
                            onPrintTestLabel(snap)
                        },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("zebra_test_print_button"),
                        border = BorderStroke(1.dp, NeonWc),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = null, tint = NeonWc, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("TEST DRUKU", color = NeonWc, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val snap = currentConfigSnapshot()
                            onAddProfile(snap.printerName, snap.ipAddress, snap.port)
                        },
                        modifier = Modifier.weight(1f).height(48.dp),
                        border = BorderStroke(1.dp, BorderDark),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("NOWY PROFIL", color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            onSaveConfig(currentConfigSnapshot())
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje),
                        modifier = Modifier.weight(1.3f).height(48.dp).testTag("zebra_save_config_button"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = Color(0xFF041710), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("ZAPISZ USTAWIENIA", color = Color(0xFF041710), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}
