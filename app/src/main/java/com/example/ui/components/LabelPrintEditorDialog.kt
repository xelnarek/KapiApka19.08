package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.LabelBarcodeType
import com.example.data.LabelLayoutStyle
import com.example.data.LabelTemplateConfig
import com.example.data.PrintLabelDraft
import com.example.data.PrinterConnectionState
import com.example.data.PrinterStatusKind
import com.example.data.ZebraDefaultTemplates
import com.example.data.ZebraPrinterConfig
import com.example.service.BarcodeEncoder
import com.example.service.ZebraZplService
import com.example.ui.theme.*

private val quickNotePresets = listOf(
    "PILNE",
    "OSTROŻNIE SZKŁO",
    "NIE PIĘTROWAĆ",
    "SPRAWDZIĆ ZAWARTOŚĆ"
)

@Composable
fun LabelPrintEditorDialog(
    draft: PrintLabelDraft,
    templates: List<LabelTemplateConfig>,
    printerConfig: ZebraPrinterConfig,
    connectionState: PrinterConnectionState,
    onUpdateDraft: (PrintLabelDraft) -> Unit,
    onApplyTemplate: (LabelTemplateConfig) -> Unit,
    onSaveTemplate: (String) -> Unit,
    onDeleteTemplate: (String) -> Unit,
    onOpenPrinterConfig: () -> Unit,
    onPrint: () -> Unit,
    onDismiss: () -> Unit
) {
    var activeTab by remember { mutableIntStateOf(if (draft.isCustomBlockMode) 1 else 0) } // 0 = SZYBKA, 1 = KREATOR KODÓW, 2 = ZPL
    var showSaveTemplateDialog by remember { mutableStateOf(false) }
    var showZoomPreview by remember { mutableStateOf(false) }
    var newTemplateName by remember { mutableStateOf("") }
    var selectedBlockId by remember { mutableStateOf<String?>(draft.customDesign.blocks.firstOrNull()?.id) }
    var weightInput by remember(draft.awb, draft.weightKg) {
        mutableStateOf(draft.weightKg?.toString() ?: "")
    }
    var previewSeriesIndex by remember(draft.colliIndex, draft.colliTotal) {
        mutableIntStateOf(draft.colliIndex.coerceIn(1, draft.colliTotal.coerceAtLeast(1)))
    }
    var serialPreviewIndex by remember(draft.serialEnabled, draft.serialCount) {
        mutableIntStateOf(0)
    }

    val clipboard = LocalClipboardManager.current
    val generatedZpl = remember(draft, printerConfig) {
        ZebraZplService.buildBatchZpl(draft, printerConfig)
    }

    val previewDraft = remember(draft, previewSeriesIndex) {
        if (draft.printAllMultiColliSeries && draft.colliTotal > 1) {
            draft.copy(colliIndex = previewSeriesIndex.coerceIn(1, draft.colliTotal.coerceAtLeast(1)))
        } else {
            draft
        }
    }

    val isPrinting = connectionState.status == PrinterStatusKind.PRINTING
    val hasIp = printerConfig.ipAddress.isNotBlank()

    val quickSymbologies = remember(draft.barcodeType) {
        when (draft.barcodeType) {
            LabelBarcodeType.CODE128 -> listOf(com.example.service.BarcodeSymbology.CODE_128)
            LabelBarcodeType.QR -> listOf(com.example.service.BarcodeSymbology.QR_CODE)
            LabelBarcodeType.DATA_MATRIX -> listOf(com.example.service.BarcodeSymbology.DATA_MATRIX)
            LabelBarcodeType.BOTH -> listOf(
                com.example.service.BarcodeSymbology.CODE_128,
                com.example.service.BarcodeSymbology.QR_CODE
            )
            LabelBarcodeType.CODE128_DATA_MATRIX -> listOf(
                com.example.service.BarcodeSymbology.CODE_128,
                com.example.service.BarcodeSymbology.DATA_MATRIX
            )
        }
    }
    val quickBarcodeValidation = remember(draft.awb, quickSymbologies, printerConfig.labelWidthMm, printerConfig.dpi) {
        val approxModule = when {
            draft.awb.length >= 18 -> 2
            draft.awb.length >= 12 -> 3
            else -> 4
        }
        BarcodeEncoder.validateSymbologies(
            symbologies = quickSymbologies,
            rawValue = draft.awb,
            labelWidthMm = printerConfig.labelWidthMm,
            dpi = printerConfig.dpi,
            moduleWidth = approxModule
        )
    }
    val customBarcodeInvalidCount = remember(draft, printerConfig, serialPreviewIndex) {
        if (!draft.isCustomBlockMode || draft.useCustomRawZpl) 0
        else draft.customDesign.blocks.count { block ->
            if (!block.isVisible || block.type != com.example.data.LabelBlockType.BARCODE) {
                false
            } else {
                val resolved = ZebraZplService.resolveTokens(
                    template = block.barcodeData,
                    draft = draft,
                    useUtf8Polish = printerConfig.useUtf8Polish,
                    serialSeqOverride = serialPreviewIndex
                )
                !BarcodeEncoder.validateBarcodePayload(
                    symbology = block.barcodeSymbology,
                    rawValue = resolved,
                    labelWidthMm = printerConfig.labelWidthMm,
                    dpi = printerConfig.dpi,
                    moduleWidth = block.barcodeModuleWidth
                ).isValid
            }
        }
    }
    val hasBlockingQuickValidationError = !draft.isCustomBlockMode && !draft.useCustomRawZpl && !quickBarcodeValidation.isValid
    val hasBlockingBarcodeError = hasBlockingQuickValidationError || customBarcodeInvalidCount > 0

    if (showZoomPreview) {
        Dialog(
            onDismissRequest = { showZoomPreview = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .widthIn(max = 520.dp),
                shape = RoundedCornerShape(18.dp),
                color = DarkBackgroundElevated,
                border = BorderStroke(1.2.dp, NeonB25.copy(alpha = 0.65f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "PODGLĄD ETYKIETY 1:1",
                                color = TextPrimary,
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            Text(
                                text = "${printerConfig.labelWidthMm}×${printerConfig.labelHeightMm} mm • ${printerConfig.dpi} DPI • ${draft.layoutStyle.label}",
                                color = NeonB25,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp
                            )
                        }
                        IconButton(onClick = { showZoomPreview = false }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Filled.Close, contentDescription = "Zamknij powiększenie", tint = TextSecondary)
                        }
                    }

                    LabelCanvasPreview(
                        draft = previewDraft,
                        printerConfig = printerConfig,
                        serialIterationIndex = serialPreviewIndex,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = { showZoomPreview = false },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonB25),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("WRÓĆ DO EDYCJI", color = Color(0xFF04101A), fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }

    if (showSaveTemplateDialog) {
        AlertDialog(
            onDismissRequest = { showSaveTemplateDialog = false },
            title = {
                Text(
                    "Zapisz własny szablon etykiety",
                    color = TextPrimary,
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Szablon zapamięta styl układu, nagłówek, wybrany typ kodu (Code 128 / QR / Data Matrix), datę i godzinę, bloki kreatora oraz własny kod ZPL.",
                        color = TextSecondary,
                        fontSize = 11.sp
                    )
                    OutlinedTextField(
                        value = newTemplateName,
                        onValueChange = { newTemplateName = it },
                        label = { Text("Nazwa szablonu", fontSize = 11.sp) },
                        placeholder = { Text("np. Paleta Paton Priorytet", color = TextMuted) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedBorderColor = NeonZostaje,
                            unfocusedBorderColor = BorderDark,
                            focusedContainerColor = SurfaceInput,
                            unfocusedContainerColor = SurfaceInput
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newTemplateName.isNotBlank()) {
                            onSaveTemplate(newTemplateName.trim())
                            newTemplateName = ""
                            showSaveTemplateDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("ZAPISZ", color = Color(0xFF041710), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showSaveTemplateDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("ANULUJ", color = TextSecondary)
                }
            },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(16.dp)
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .widthIn(max = 720.dp)
                .fillMaxHeight(0.93f),
            shape = RoundedCornerShape(18.dp),
            color = DarkBackgroundElevated,
            border = BorderStroke(1.2.dp, NeonB25.copy(alpha = 0.55f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp)
            ) {
                // Pasek górny Studia Etykiet
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "EDYTOR & DRUK ETYKIETY ${printerConfig.labelWidthMm}×${printerConfig.labelHeightMm}",
                            color = TextPrimary,
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.5.sp
                        )
                        Row(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onOpenPrinterConfig() }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .background(
                                        when {
                                            !hasIp -> NeonWc
                                            connectionState.status == PrinterStatusKind.ERROR -> NeonError
                                            else -> NeonZostaje
                                        },
                                        CircleShape
                                    )
                            )
                            Text(
                                text = if (hasIp) "${printerConfig.printerName} (${printerConfig.ipAddress}:${printerConfig.port} • ${printerConfig.dpi} DPI)"
                                else "Brak IP drukarki — kliknij aby skonfigurować",
                                color = if (hasIp) NeonB25 else NeonWc,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Icon(Icons.Filled.Settings, contentDescription = "Konfiguracja drukarki", tint = NeonB25, modifier = Modifier.size(13.dp))
                        }
                    }

                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "Zamknij edytor", tint = TextSecondary)
                    }
                }

                // Przełącznik 3 zakładek: SZYBKA ETYKIETA / KREATOR KODÓW / KOD ZPL II
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SurfaceInput, RoundedCornerShape(10.dp))
                        .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("SZYBKA ETYKIETA", "KREATOR KODÓW", "KOD ZPL II").forEachIndexed { idx, title ->
                        val sel = activeTab == idx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    when {
                                        sel && idx == 1 -> NeonZostaje.copy(alpha = 0.2f)
                                        sel -> NeonB25.copy(alpha = 0.2f)
                                        else -> Color.Transparent
                                    }
                                )
                                .border(
                                    1.dp,
                                    when {
                                        sel && idx == 1 -> NeonZostaje
                                        sel -> NeonB25
                                        else -> Color.Transparent
                                    },
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable {
                                    activeTab = idx
                                    if (idx == 0 && draft.isCustomBlockMode) {
                                        onUpdateDraft(draft.copy(isCustomBlockMode = false))
                                    } else if (idx == 1 && !draft.isCustomBlockMode) {
                                        onUpdateDraft(draft.copy(isCustomBlockMode = true))
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = title,
                                color = when {
                                    sel && idx == 1 -> NeonZostaje
                                    sel -> NeonB25
                                    else -> TextSecondary
                                },
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Główna zawartość przewijana
                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    modifier = Modifier.weight(1f),
                    label = "labelEditorTab"
                ) { tab ->
                    if (tab == 0) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Podgląd termiczny na żywo (wyśrodkowany, kliknięcie powiększa)
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                LabelCanvasPreview(
                                    draft = previewDraft,
                                    printerConfig = printerConfig,
                                    onClick = { showZoomPreview = true },
                                    modifier = Modifier.widthIn(max = 268.dp)
                                )

                                // Scrubber podglądu kolejnych sztuk wielopaczki (1/N .. N/N)
                                if (draft.colliTotal > 1) {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(SurfaceInput)
                                            .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                                            .padding(horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        IconButton(
                                            onClick = {
                                                val prev = if (previewSeriesIndex > 1) previewSeriesIndex - 1 else draft.colliTotal
                                                previewSeriesIndex = prev
                                                if (!draft.printAllMultiColliSeries) {
                                                    onUpdateDraft(draft.copy(colliIndex = prev))
                                                }
                                            },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Poprzednia sztuka", tint = NeonB25)
                                        }
                                        Text(
                                            text = "SZTUKA $previewSeriesIndex / ${draft.colliTotal}",
                                            color = TextPrimary,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.5.sp
                                        )
                                        IconButton(
                                            onClick = {
                                                val next = if (previewSeriesIndex < draft.colliTotal) previewSeriesIndex + 1 else 1
                                                previewSeriesIndex = next
                                                if (!draft.printAllMultiColliSeries) {
                                                    onUpdateDraft(draft.copy(colliIndex = next))
                                                }
                                            },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Następna sztuka", tint = NeonB25)
                                        }
                                    }
                                }
                            }

                            // Pasek wyboru i zapisu szablonów
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("SZABLON ETYKIETY", color = NeonB25, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                TextButton(
                                    onClick = { showSaveTemplateDialog = true },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.Save, contentDescription = null, tint = NeonZostaje, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("ZAPISZ JAKO WŁASNY", color = NeonZostaje, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                templates.forEach { tpl ->
                                    val sel = draft.templateId == tpl.id
                                    Row(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(if (sel) NeonB25.copy(alpha = 0.18f) else SurfaceDark)
                                            .border(1.dp, if (sel) NeonB25 else BorderDark, RoundedCornerShape(9.dp))
                                            .clickable {
                                                onApplyTemplate(tpl)
                                                activeTab = if (tpl.isCustomBlockMode) 1 else 0
                                                selectedBlockId = tpl.customDesign?.blocks?.firstOrNull()?.id
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = tpl.name,
                                            color = if (sel) NeonB25 else TextPrimary,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (!tpl.isBuiltIn) {
                                            IconButton(
                                                onClick = { onDeleteTemplate(tpl.id) },
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                Icon(Icons.Filled.Delete, contentDescription = "Usuń szablon", tint = NeonError, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                            }

                            // Styl układu etykiety (STANDARD / WIELKI SEKTOR / PALETA)
                            Text("STYL UKŁADU ETYKIETY", color = NeonB25, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                LabelLayoutStyle.entries.forEach { style ->
                                    val sel = draft.layoutStyle == style
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(if (sel) NeonZostaje.copy(alpha = 0.18f) else SurfaceDark)
                                            .border(1.dp, if (sel) NeonZostaje else BorderDark, RoundedCornerShape(9.dp))
                                            .clickable { onUpdateDraft(draft.copy(layoutStyle = style)) }
                                            .padding(horizontal = 6.dp, vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = style.label,
                                            color = if (sel) NeonZostaje else TextSecondary,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            // Flagi priorytetowe (PRIORYTET / OSTROŻNIE SZKŁO)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (draft.isPriority) NeonWc.copy(alpha = 0.22f) else SurfaceDark)
                                        .border(1.dp, if (draft.isPriority) NeonWc else BorderDark, RoundedCornerShape(10.dp))
                                        .clickable { onUpdateDraft(draft.copy(isPriority = !draft.isPriority)) }
                                        .padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(Icons.Filled.Bolt, contentDescription = null, tint = if (draft.isPriority) NeonWc else TextMuted, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "PRIORYTET",
                                        color = if (draft.isPriority) NeonWc else TextSecondary,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (draft.isFragile) NeonError.copy(alpha = 0.2f) else SurfaceDark)
                                        .border(1.dp, if (draft.isFragile) NeonError else BorderDark, RoundedCornerShape(10.dp))
                                        .clickable { onUpdateDraft(draft.copy(isFragile = !draft.isFragile)) }
                                        .padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(Icons.Filled.Warning, contentDescription = null, tint = if (draft.isFragile) NeonError else TextMuted, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "OSTROŻNIE SZKŁO",
                                        color = if (draft.isFragile) NeonError else TextSecondary,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            // Pola edytowalne formularza
                            OutlinedTextField(
                                value = draft.headerText,
                                onValueChange = { onUpdateDraft(draft.copy(headerText = it.uppercase())) },
                                label = { Text("Nagłówek etykiety", fontSize = 11.sp) },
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
                                    value = draft.awb,
                                    onValueChange = { input ->
                                        val keepCase = draft.barcodeType == LabelBarcodeType.QR ||
                                            draft.barcodeType == LabelBarcodeType.DATA_MATRIX
                                        onUpdateDraft(draft.copy(awb = if (keepCase) input else input.uppercase()))
                                    },
                                    label = { Text("Numer AWB / dane kodu", fontSize = 11.sp) },
                                    isError = !quickBarcodeValidation.isValid,
                                    singleLine = true,
                                    textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, color = TextPrimary),
                                    modifier = Modifier.weight(1.4f),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = TextPrimary,
                                        unfocusedTextColor = TextPrimary,
                                        focusedBorderColor = if (!quickBarcodeValidation.isValid) NeonError else NeonB25,
                                        unfocusedBorderColor = if (!quickBarcodeValidation.isValid) NeonError.copy(alpha = 0.7f) else BorderDark,
                                        errorBorderColor = NeonError,
                                        focusedContainerColor = SurfaceInput,
                                        unfocusedContainerColor = SurfaceInput
                                    )
                                )

                                OutlinedTextField(
                                    value = draft.sector,
                                    onValueChange = { onUpdateDraft(draft.copy(sector = it.uppercase())) },
                                    label = { Text("Sektor / Strefa", fontSize = 11.sp) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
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

                            // Szybki wybór sektora
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("PATON", "B25", "B10", "WC", "ZOSTAJE").forEach { sec ->
                                    val c = when (sec) {
                                        "PATON" -> NeonPaton
                                        "B25" -> NeonB25
                                        "B10" -> NeonB10
                                        "WC" -> NeonWc
                                        else -> NeonZostaje
                                    }
                                    val sel = draft.sector.equals(sec, ignoreCase = true)
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (sel) c.copy(alpha = 0.22f) else SurfaceDark)
                                            .border(1.dp, if (sel) c else BorderDark, RoundedCornerShape(8.dp))
                                            .clickable { onUpdateDraft(draft.copy(sector = sec)) }
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(sec, color = if (sel) c else TextSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            // Przewoźnik + Colli + Waga
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = draft.carrier,
                                    onValueChange = { onUpdateDraft(draft.copy(carrier = it.uppercase())) },
                                    label = { Text("Przewoźnik", fontSize = 11.sp) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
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
                                    value = draft.colliIndex.toString(),
                                    onValueChange = { v ->
                                        val n = v.filter { it.isDigit() }.toIntOrNull() ?: 1
                                        onUpdateDraft(draft.copy(colliIndex = n.coerceAtLeast(1)))
                                    },
                                    label = { Text("Szt. nr", fontSize = 11.sp) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(0.65f),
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
                                    value = draft.colliTotal.toString(),
                                    onValueChange = { v ->
                                        val t = v.filter { it.isDigit() }.toIntOrNull() ?: 1
                                        onUpdateDraft(draft.copy(colliTotal = t.coerceAtLeast(1)))
                                    },
                                    label = { Text("Z ilu", fontSize = 11.sp) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(0.65f),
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
                                    value = weightInput,
                                    onValueChange = { v ->
                                        weightInput = v
                                        val parsed = v.replace(',', '.').toDoubleOrNull()
                                        onUpdateDraft(draft.copy(weightKg = parsed))
                                    },
                                    label = { Text("Kg", fontSize = 11.sp) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(0.8f),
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

                            // Data i godzina + Nr zlecenia / Ref
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = draft.timestamp,
                                    onValueChange = { onUpdateDraft(draft.copy(timestamp = it)) },
                                    label = { Text("Data i godzina", fontSize = 11.sp) },
                                    placeholder = { Text("np. 29.11.2026 14:30", color = TextMuted, fontSize = 10.sp) },
                                    singleLine = true,
                                    trailingIcon = {
                                        IconButton(
                                            onClick = {
                                                val nowStr = java.text.SimpleDateFormat(
                                                    "dd.MM.yyyy HH:mm",
                                                    java.util.Locale.getDefault()
                                                ).format(java.util.Date())
                                                onUpdateDraft(draft.copy(timestamp = nowStr, showTimestamp = true))
                                            },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                Icons.Filled.Refresh,
                                                contentDescription = "Wstaw aktualną datę i godzinę",
                                                tint = NeonB25,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    },
                                    modifier = Modifier.weight(1.15f),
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
                                    value = draft.referenceCode,
                                    onValueChange = { onUpdateDraft(draft.copy(referenceCode = it.uppercase())) },
                                    label = { Text("Nr zlecenia / Ref", fontSize = 11.sp) },
                                    placeholder = { Text("np. ZLC-409", color = TextMuted, fontSize = 10.5.sp) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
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

                            OutlinedTextField(
                                value = draft.note,
                                onValueChange = { onUpdateDraft(draft.copy(note = it)) },
                                label = { Text("Uwagi / własny opis na etykiecie", fontSize = 11.sp) },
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

                            // Szybkie gotowe dopiski do uwag
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                quickNotePresets.forEach { preset ->
                                    val active = draft.note.contains(preset, ignoreCase = true)
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (active) NeonB25.copy(alpha = 0.2f) else SurfaceDark)
                                            .border(1.dp, if (active) NeonB25 else BorderDark, RoundedCornerShape(8.dp))
                                            .clickable {
                                                val nextNote = if (active) {
                                                    draft.note.replace(preset, "", ignoreCase = true)
                                                        .replace("•", "")
                                                        .trim()
                                                } else if (draft.note.isBlank()) {
                                                    preset
                                                } else {
                                                    "${draft.note.trim()} • $preset"
                                                }
                                                onUpdateDraft(draft.copy(note = nextNote))
                                            }
                                            .padding(horizontal = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (active) "✓ $preset" else "+ $preset",
                                            color = if (active) NeonB25 else TextSecondary,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            // Selektor typu kodu kreskowego + automatyczna walidacja danych wejściowych
                            Text("TYP KODU KRESKOWEGO (WALIDACJA NA ŻYWO)", color = NeonB25, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                LabelBarcodeType.entries.forEach { bType ->
                                    val sel = draft.barcodeType == bType
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (sel) NeonB25.copy(alpha = 0.2f) else SurfaceDark)
                                            .border(1.dp, if (sel) NeonB25 else BorderDark, RoundedCornerShape(8.dp))
                                            .clickable { onUpdateDraft(draft.copy(barcodeType = bType)) }
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(bType.label, color = if (sel) NeonB25 else TextSecondary, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            val qValColor = when {
                                !quickBarcodeValidation.isValid -> NeonError
                                quickBarcodeValidation.isDensityWarning -> NeonWc
                                else -> NeonZostaje
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(qValColor.copy(alpha = 0.14f))
                                    .border(1.dp, qValColor.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                                    .padding(10.dp)
                                    .testTag("quick_barcode_validation_banner"),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(
                                        imageVector = if (quickBarcodeValidation.isValid && !quickBarcodeValidation.isDensityWarning) {
                                            Icons.Filled.CheckCircle
                                        } else {
                                            Icons.Filled.Warning
                                        },
                                        contentDescription = null,
                                        tint = qValColor,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = quickBarcodeValidation.statusMessage,
                                        color = qValColor,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                val fixVal = quickBarcodeValidation.suggestedFixValue
                                if (fixVal != null && fixVal != draft.awb) {
                                    OutlinedButton(
                                        onClick = { onUpdateDraft(draft.copy(awb = fixVal)) },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                        border = BorderStroke(1.dp, qValColor),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Icon(Icons.Filled.AutoFixHigh, contentDescription = null, tint = qValColor, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("NAPRAW DANE: $fixVal", color = qValColor, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            // Przełączniki widoczności sekcji
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(SurfaceDark)
                                    .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                EditorToggleRow("Duży pas sektora", draft.showSectorBanner) {
                                    onUpdateDraft(draft.copy(showSectorBanner = it))
                                }
                                EditorToggleRow("Znacznik przewoźnika (DHL / FEDEX)", draft.showCarrierBadge) {
                                    onUpdateDraft(draft.copy(showCarrierBadge = it))
                                }
                                EditorToggleRow("Ramka ilości sztuk (Colli)", draft.showColliBox) {
                                    onUpdateDraft(draft.copy(showColliBox = it))
                                }
                                EditorToggleRow("Ramka wagi brutto (kg)", draft.showWeightBox) {
                                    onUpdateDraft(draft.copy(showWeightBox = it))
                                }
                                EditorToggleRow("Ramka Data i godzina + Operator", draft.showTimestamp) {
                                    onUpdateDraft(draft.copy(showTimestamp = it))
                                }
                                if (draft.colliTotal > 1) {
                                    EditorToggleRow("Drukuj serię etykiet (1/${draft.colliTotal} .. ${draft.colliTotal}/${draft.colliTotal})", draft.printAllMultiColliSeries) {
                                        onUpdateDraft(draft.copy(printAllMultiColliSeries = it))
                                    }
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    val converted = ZebraDefaultTemplates.buildCustomFromClassicDraft(draft)
                                    onUpdateDraft(
                                        draft.copy(
                                            isCustomBlockMode = true,
                                            customDesign = converted
                                        )
                                    )
                                    selectedBlockId = converted.blocks.firstOrNull()?.id
                                    activeTab = 1
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                border = BorderStroke(1.dp, NeonZostaje),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Filled.AutoFixHigh, contentDescription = null, tint = NeonZostaje, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("OTWÓRZ TEN UKŁAD W KREATORZE KODÓW I BLOKÓW", color = NeonZostaje, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    } else if (tab == 1) {
                        // Zakładka 2: Kreator Dowolnych Kodów Kreskowych i Wyglądu Bloków
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CustomDesignLabelPreview(
                                    draft = previewDraft.copy(isCustomBlockMode = true),
                                    printerConfig = printerConfig,
                                    serialIterationIndex = serialPreviewIndex,
                                    selectedBlockId = selectedBlockId,
                                    onSelectBlock = { clickedId -> selectedBlockId = clickedId },
                                    onClick = { showZoomPreview = true },
                                    modifier = Modifier.widthIn(max = 268.dp)
                                )

                                if (draft.serialEnabled && draft.serialCount > 1) {
                                    val currentSeqToken = BarcodeEncoder.formatSerialToken(
                                        start = draft.serialStart,
                                        step = draft.serialStep,
                                        iterationIndex = serialPreviewIndex,
                                        padDigits = draft.serialPadDigits
                                    )
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(SurfaceInput)
                                            .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                                            .padding(horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        IconButton(
                                            onClick = {
                                                serialPreviewIndex = if (serialPreviewIndex > 0) serialPreviewIndex - 1 else (draft.serialCount - 1).coerceAtLeast(0)
                                            },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Poprzedni numer seryjny", tint = NeonZostaje)
                                        }
                                        Text(
                                            text = "SERIA ${serialPreviewIndex + 1}/${draft.serialCount} (#$currentSeqToken)",
                                            color = NeonZostaje,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp
                                        )
                                        IconButton(
                                            onClick = {
                                                serialPreviewIndex = if (serialPreviewIndex < draft.serialCount - 1) serialPreviewIndex + 1 else 0
                                            },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Następny numer seryjny", tint = NeonZostaje)
                                        }
                                    }
                                }
                            }

                            // Szybki wybór szablonów (w tym własnych i blokowych) + Zapis
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("SZABLONY KODÓW I ETYKIET", color = NeonB25, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                TextButton(
                                    onClick = { showSaveTemplateDialog = true },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.Save, contentDescription = null, tint = NeonZostaje, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("ZAPISZ PROJEKT", color = NeonZostaje, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                templates.forEach { tpl ->
                                    val sel = draft.templateId == tpl.id
                                    Row(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(if (sel) NeonZostaje.copy(alpha = 0.2f) else SurfaceDark)
                                            .border(1.dp, if (sel) NeonZostaje else BorderDark, RoundedCornerShape(9.dp))
                                            .clickable {
                                                onApplyTemplate(tpl)
                                                if (!tpl.isCustomBlockMode) {
                                                    activeTab = 0
                                                } else {
                                                    selectedBlockId = tpl.customDesign?.blocks?.firstOrNull()?.id
                                                }
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = tpl.name,
                                            color = if (sel) NeonZostaje else TextPrimary,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (!tpl.isBuiltIn) {
                                            IconButton(
                                                onClick = { onDeleteTemplate(tpl.id) },
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                Icon(Icons.Filled.Delete, contentDescription = "Usuń szablon", tint = NeonError, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                            }

                            CustomBarcodeBuilderPanel(
                                draft = draft.copy(isCustomBlockMode = true),
                                printerConfig = printerConfig,
                                selectedBlockId = selectedBlockId,
                                serialPreviewIndex = serialPreviewIndex,
                                onSelectBlock = { selectedBlockId = it },
                                onUpdateDraft = { updated -> onUpdateDraft(updated.copy(isCustomBlockMode = true)) }
                            )
                        }
                    } else {
                        // Zakładka 2: Edytor surowego kodu ZPL II
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                                    Switch(
                                        checked = draft.useCustomRawZpl,
                                        onCheckedChange = { checked ->
                                            val initialRaw = if (checked && draft.rawZplOverride.isBlank()) generatedZpl else draft.rawZplOverride
                                            onUpdateDraft(draft.copy(useCustomRawZpl = checked, rawZplOverride = initialRaw))
                                        },
                                        colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF041710), checkedTrackColor = NeonZostaje)
                                    )
                                    Column {
                                        Text("Własny tryb ZPL", color = TextPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = "${generatedZpl.length} B • ${printerConfig.labelWidthMm}×${printerConfig.labelHeightMm} mm • ${printerConfig.dpi} DPI",
                                            color = TextSecondary,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 9.sp
                                        )
                                    }
                                }

                                OutlinedButton(
                                    onClick = { clipboard.setText(AnnotatedString(generatedZpl)) },
                                    modifier = Modifier.height(48.dp),
                                    border = BorderStroke(1.dp, NeonB25),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = NeonB25, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("KOPIUJ ZPL", color = NeonB25, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            Text(
                                text = "Zmienne dynamiczne: {{AWB}}, {{SECTOR}}, {{CARRIER}}, {{COLLI}}, {{WEIGHT}}, {{LOCATION}}, {{REF}}, {{FLAGS}}, {{SEQ}}, {{NOTE}}, {{TIME}}, {{HEADER}}, {{OPERATOR}}",
                                color = TextSecondary,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.5.sp
                            )

                            OutlinedTextField(
                                value = if (draft.useCustomRawZpl) draft.rawZplOverride else generatedZpl,
                                onValueChange = { edited ->
                                    if (draft.useCustomRawZpl) {
                                        onUpdateDraft(draft.copy(rawZplOverride = edited))
                                    }
                                },
                                readOnly = !draft.useCustomRawZpl,
                                textStyle = TextStyle(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    color = if (draft.useCustomRawZpl) NeonZostaje else TextSecondary,
                                    lineHeight = 16.sp
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 300.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextSecondary,
                                    focusedBorderColor = NeonB25,
                                    unfocusedBorderColor = BorderDark,
                                    focusedContainerColor = SurfaceInput,
                                    unfocusedContainerColor = SurfaceInput
                                ),
                                shape = RoundedCornerShape(10.dp)
                            )

                            if (draft.useCustomRawZpl) {
                                OutlinedButton(
                                    onClick = {
                                        val resetZpl = ZebraZplService.buildBatchZpl(draft.copy(useCustomRawZpl = false), printerConfig)
                                        onUpdateDraft(draft.copy(rawZplOverride = resetZpl))
                                    },
                                    modifier = Modifier.fillMaxWidth().height(48.dp),
                                    border = BorderStroke(1.dp, NeonWc)
                                ) {
                                    Text("WYGENERUJ PONOWNIE Z FORMULARZA", color = NeonWc, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Dolny pasek: Licznik kopii + Główny przycisk DRUKUJ NA ZEBRA (min 48-52dp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .height(52.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceInput)
                            .border(1.dp, BorderDark, RoundedCornerShape(12.dp)),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { onUpdateDraft(draft.copy(copies = (draft.copies - 1).coerceAtLeast(1))) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Filled.Remove, contentDescription = "Mniej kopii", tint = TextPrimary, modifier = Modifier.size(18.dp))
                        }
                        Text(
                            text = "${draft.copies}×",
                            color = NeonB25,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                        IconButton(
                            onClick = { onUpdateDraft(draft.copy(copies = (draft.copies + 1).coerceAtMost(50))) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Więcej kopii", tint = TextPrimary, modifier = Modifier.size(18.dp))
                        }
                    }

                    Button(
                        onClick = {
                            if (hasIp) onPrint() else onOpenPrinterConfig()
                        },
                        enabled = !isPrinting && (!hasIp || !hasBlockingBarcodeError),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = when {
                                !hasIp -> NeonWc
                                hasBlockingBarcodeError -> NeonError.copy(alpha = 0.45f)
                                else -> NeonZostaje
                            }
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("editor_print_confirm_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (isPrinting) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color(0xFF041710), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("WYSYŁANIE ZPL...", color = Color(0xFF041710), fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                        } else {
                            Icon(Icons.Filled.Print, contentDescription = null, tint = Color(0xFF041710), modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = when {
                                    !hasIp -> "USTAW IP DRUKARKI"
                                    hasBlockingBarcodeError -> "POPRAW DANE KODU"
                                    draft.serialEnabled && draft.serialCount > 1 -> "DRUKUJ SERIĘ (${draft.serialCount}×${draft.copies})"
                                    draft.printAllMultiColliSeries && draft.colliTotal > 1 -> "DRUKUJ SERIĘ (${draft.colliTotal}×${draft.copies})"
                                    else -> "DRUKUJ NA ZEBRA"
                                },
                                color = Color(0xFF041710),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 12.sp,
                                letterSpacing = 0.4.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable { onCheckedChange(!checked) },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = TextPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF041710), checkedTrackColor = NeonB25)
        )
    }
}
