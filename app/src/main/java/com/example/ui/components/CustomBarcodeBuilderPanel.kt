package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BannerVisualStyle
import com.example.data.CustomLabelDesign
import com.example.data.LabelBlock
import com.example.data.LabelBlockType
import com.example.data.LabelBorderStyle
import com.example.data.LabelDensityPreset
import com.example.data.LabelFontSize
import com.example.data.LabelTextAlign
import com.example.data.PrintLabelDraft
import com.example.data.ZebraPrinterConfig
import com.example.service.BarcodeEncoder
import com.example.service.BarcodeSymbology
import com.example.service.ZebraZplService
import com.example.ui.theme.*
import kotlin.math.roundToInt

private val variableTokens = listOf(
    "{{AWB}}" to "AWB",
    "{{SECTOR}}" to "SEKTOR",
    "{{TIME}}" to "DATA / GODZ.",
    "{{REF}}" to "ZLECENIE",
    "{{SEQ}}" to "SERIA",
    "{{COLLI}}" to "SZTUKI",
    "{{WEIGHT}}" to "WAGA",
    "{{OPERATOR}}" to "OPERATOR"
)

private val barcodeContentPresets = listOf(
    "GS1" to "(01)05901234567893(10){{SEQ}}",
    "EAN" to "5901234567893",
    "REGAŁ" to "REG-A01-P02",
    "URL" to "https://wms.local/pkg/{{AWB}}",
    "SERIA" to "SN-2026-{{SEQ}}"
)

@Composable
fun CustomBarcodeBuilderPanel(
    draft: PrintLabelDraft,
    printerConfig: ZebraPrinterConfig,
    selectedBlockId: String?,
    serialPreviewIndex: Int,
    onSelectBlock: (String?) -> Unit,
    onUpdateDraft: (PrintLabelDraft) -> Unit
) {
    val design = draft.customDesign

    fun updateDesign(transform: (CustomLabelDesign) -> CustomLabelDesign) {
        onUpdateDraft(draft.copy(customDesign = transform(draft.customDesign)))
    }

    fun updateBlock(blockId: String, transform: (LabelBlock) -> LabelBlock) {
        updateDesign { d ->
            d.copy(blocks = d.blocks.map { if (it.id == blockId) transform(it) else it })
        }
    }

    fun addBlock(type: LabelBlockType) {
        val newId = "blk_${System.currentTimeMillis()}_${(100..999).random()}"
        val newBlock = when (type) {
            LabelBlockType.BARCODE -> LabelBlock(
                id = newId,
                type = LabelBlockType.BARCODE,
                secondaryLabel = "WŁASNY KOD KRESKOWY",
                barcodeSymbology = BarcodeSymbology.CODE_128,
                barcodeData = if (draft.awb.isNotBlank()) draft.awb else "KAPIKLUSKA-{{SEQ}}",
                barcodeHeightDots = 140,
                barcodeModuleWidth = 3,
                barcodeShowHumanText = true
            )
            LabelBlockType.HEADER_BANNER -> LabelBlock(
                id = newId,
                type = LabelBlockType.HEADER_BANNER,
                text = "NOWY NAGŁÓWEK",
                align = LabelTextAlign.CENTER,
                fontSize = LabelFontSize.L,
                bannerStyle = BannerVisualStyle.INVERTED_SOLID
            )
            LabelBlockType.TEXT -> LabelBlock(
                id = newId,
                type = LabelBlockType.TEXT,
                text = "Opis: {{SECTOR}} • {{TIME}}",
                align = LabelTextAlign.LEFT,
                fontSize = LabelFontSize.S
            )
            LabelBlockType.KEY_VALUE_ROW -> LabelBlock(
                id = newId,
                type = LabelBlockType.KEY_VALUE_ROW,
                text = "DATA I GODZ.",
                secondaryLabel = "{{TIME}}",
                secondaryValue = "ZLECENIE | {{REF}}"
            )
            LabelBlockType.DIVIDER -> LabelBlock(
                id = newId,
                type = LabelBlockType.DIVIDER,
                dividerThicknessDots = 3,
                isHazardStrip = false
            )
        }
        updateDesign { d -> d.copy(blocks = d.blocks + newBlock) }
        onSelectBlock(newId)
    }

    fun moveBlock(index: Int, delta: Int) {
        val list = design.blocks.toMutableList()
        val target = index + delta
        if (index in list.indices && target in list.indices) {
            val item = list.removeAt(index)
            list.add(target, item)
            updateDesign { it.copy(blocks = list) }
        }
    }

    fun duplicateBlock(index: Int) {
        val list = design.blocks.toMutableList()
        if (index !in list.indices) return
        val copyId = "blk_${System.currentTimeMillis()}_${(100..999).random()}"
        val duplicated = list[index].copy(id = copyId)
        list.add(index + 1, duplicated)
        updateDesign { it.copy(blocks = list) }
        onSelectBlock(copyId)
    }

    fun deleteBlock(blockId: String) {
        updateDesign { d -> d.copy(blocks = d.blocks.filterNot { it.id == blockId }) }
        if (selectedBlockId == blockId) onSelectBlock(null)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // 1. Globalny wygląd etykiety (ramka, odstępy, margines, siatka)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(SurfaceDark)
                .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.ViewAgenda, contentDescription = null, tint = NeonB25, modifier = Modifier.size(16.dp))
                    Text("WYGLĄD GLOBALNY ETYKIETY", color = NeonB25, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }

                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (design.showGridInPreview) NeonB25.copy(alpha = 0.2f) else SurfaceInput)
                        .border(1.dp, if (design.showGridInPreview) NeonB25 else BorderDark, RoundedCornerShape(8.dp))
                        .clickable { updateDesign { it.copy(showGridInPreview = !it.showGridInPreview) } }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Filled.GridOn, contentDescription = "Siatka podglądu", tint = if (design.showGridInPreview) NeonB25 else TextMuted, modifier = Modifier.size(13.dp))
                    Text("SIATKA", color = if (design.showGridInPreview) NeonB25 else TextSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }

            // Styl ramki
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                LabelBorderStyle.entries.forEach { border ->
                    val sel = design.borderStyle == border
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (sel) NeonB25.copy(alpha = 0.2f) else SurfaceInput)
                            .border(1.dp, if (sel) NeonB25 else BorderDark, RoundedCornerShape(8.dp))
                            .clickable { updateDesign { it.copy(borderStyle = border) } },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(border.label, color = if (sel) NeonB25 else TextSecondary, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Gęstość odstępów + Margines
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                LabelDensityPreset.entries.forEach { preset ->
                    val sel = design.density == preset
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (sel) NeonZostaje.copy(alpha = 0.18f) else SurfaceInput)
                            .border(1.dp, if (sel) NeonZostaje else BorderDark, RoundedCornerShape(8.dp))
                            .clickable { updateDesign { it.copy(density = preset) } },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Odstęp: ${preset.label}", color = if (sel) NeonZostaje else TextSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                listOf(12 to "Marg. wąski", 24 to "Marg. std", 36 to "Marg. szeroki").forEach { (dots, lbl) ->
                    val sel = design.marginDots == dots
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (sel) NeonWc.copy(alpha = 0.18f) else SurfaceInput)
                            .border(1.dp, if (sel) NeonWc else BorderDark, RoundedCornerShape(8.dp))
                            .clickable { updateDesign { it.copy(marginDots = dots) } },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(lbl, color = if (sel) NeonWc else TextSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 2. Generator seryjny kodów {{SEQ}}
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(SurfaceDark)
                .border(1.dp, if (draft.serialEnabled) NeonZostaje.copy(alpha = 0.6f) else BorderDark, RoundedCornerShape(12.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clickable { onUpdateDraft(draft.copy(serialEnabled = !draft.serialEnabled)) },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("GENERATOR NUMERACJI SERYJNEJ {{SEQ}}", color = if (draft.serialEnabled) NeonZostaje else TextPrimary, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    Text("Automatycznie zwiększa numer {{SEQ}} w kodach i napisach", color = TextSecondary, fontSize = 9.5.sp)
                }
                Switch(
                    checked = draft.serialEnabled,
                    onCheckedChange = { onUpdateDraft(draft.copy(serialEnabled = it)) },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF041710), checkedTrackColor = NeonZostaje)
                )
            }

            if (draft.serialEnabled) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = draft.serialStart.toString(),
                        onValueChange = { v -> onUpdateDraft(draft.copy(serialStart = v.filter { it.isDigit() }.toIntOrNull() ?: 1)) },
                        label = { Text("Start", fontSize = 10.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        colors = darkFieldColors()
                    )
                    OutlinedTextField(
                        value = draft.serialStep.toString(),
                        onValueChange = { v -> onUpdateDraft(draft.copy(serialStep = (v.filter { it.isDigit() }.toIntOrNull() ?: 1).coerceAtLeast(1))) },
                        label = { Text("Krok", fontSize = 10.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(0.8f),
                        colors = darkFieldColors()
                    )
                    OutlinedTextField(
                        value = draft.serialCount.toString(),
                        onValueChange = { v -> onUpdateDraft(draft.copy(serialCount = (v.filter { it.isDigit() }.toIntOrNull() ?: 1).coerceIn(1, 200))) },
                        label = { Text("Ilość", fontSize = 10.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(0.9f),
                        colors = darkFieldColors()
                    )
                    OutlinedTextField(
                        value = draft.serialPadDigits.toString(),
                        onValueChange = { v -> onUpdateDraft(draft.copy(serialPadDigits = (v.filter { it.isDigit() }.toIntOrNull() ?: 4).coerceIn(1, 8))) },
                        label = { Text("Zera", fontSize = 10.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(0.8f),
                        colors = darkFieldColors()
                    )
                }
                val firstSeq = BarcodeEncoder.formatSerialToken(draft.serialStart, draft.serialStep, 0, draft.serialPadDigits)
                val lastSeq = BarcodeEncoder.formatSerialToken(draft.serialStart, draft.serialStep, (draft.serialCount - 1).coerceAtLeast(0), draft.serialPadDigits)
                Text(
                    text = "Zakres wydruku {{SEQ}}: $firstSeq  →  $lastSeq (${draft.serialCount} etykiet)",
                    color = NeonZostaje,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // 3. Pasek dodawania nowych bloków
        Text("DODAJ ELEMENT DO ETYKIETY", color = NeonB25, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                LabelBlockType.BARCODE to "+ KOD KRESKOWY",
                LabelBlockType.HEADER_BANNER to "+ BANER",
                LabelBlockType.TEXT to "+ TEKST",
                LabelBlockType.KEY_VALUE_ROW to "+ PARA PÓL",
                LabelBlockType.DIVIDER to "+ LINIA / PAS"
            ).forEach { (type, title) ->
                OutlinedButton(
                    onClick = { addBlock(type) },
                    modifier = Modifier.heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, if (type == LabelBlockType.BARCODE) NeonZostaje else NeonB25.copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(9.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp)
                ) {
                    Icon(
                        imageVector = if (type == LabelBlockType.BARCODE) Icons.Filled.QrCode2 else Icons.Filled.Add,
                        contentDescription = null,
                        tint = if (type == LabelBlockType.BARCODE) NeonZostaje else NeonB25,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(title, color = if (type == LabelBlockType.BARCODE) NeonZostaje else NeonB25, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // 4. Warstwy / Lista bloków (kliknij blok żeby rozwinąć pełny edytor)
        Text("ELEMENTY NA ETYKIECIE (${design.blocks.size}) — DOTKNIJ ABY EDYTOWAĆ", color = TextSecondary, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
        design.blocks.forEachIndexed { index, block ->
            val isSelected = selectedBlockId == block.id
            val blockSummary = when (block.type) {
                LabelBlockType.BARCODE -> "${block.barcodeSymbology.title}: ${block.barcodeData.ifBlank { "brak" }}"
                LabelBlockType.HEADER_BANNER -> "${block.bannerStyle.label}: ${block.text}"
                LabelBlockType.TEXT -> block.text.ifBlank { "Pusty tekst" }
                LabelBlockType.KEY_VALUE_ROW -> "${block.text} / ${block.secondaryValue}"
                LabelBlockType.DIVIDER -> if (block.isHazardStrip) "Pas ostrzegawczy" else "Linia pozioma"
            }

            val blockBarcodeInvalid = block.isVisible && block.type == LabelBlockType.BARCODE && run {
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

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isSelected) SurfaceInput else SurfaceDark)
                    .border(
                        width = if (isSelected || blockBarcodeInvalid) 1.5.dp else 1.dp,
                        color = when {
                            blockBarcodeInvalid -> NeonError
                            isSelected -> NeonB25
                            else -> BorderDark
                        },
                        shape = RoundedCornerShape(12.dp)
                    )
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clickable { onSelectBlock(if (isSelected) null else block.id) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(
                                text = "${index + 1}. ${block.type.label}",
                                color = when {
                                    blockBarcodeInvalid -> NeonError
                                    isSelected -> NeonB25
                                    else -> TextPrimary
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (blockBarcodeInvalid) {
                                Icon(
                                    Icons.Filled.Warning,
                                    contentDescription = "Błąd danych kodu",
                                    tint = NeonError,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                        Text(
                            text = blockSummary,
                            color = if (block.isVisible) TextSecondary else TextMuted,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 9.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { moveBlock(index, -1) },
                            enabled = index > 0,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Filled.ArrowUpward, contentDescription = "W górę", tint = if (index > 0) TextPrimary else TextMuted, modifier = Modifier.size(16.dp))
                        }
                        IconButton(
                            onClick = { moveBlock(index, 1) },
                            enabled = index < design.blocks.lastIndex,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Filled.ArrowDownward, contentDescription = "W dół", tint = if (index < design.blocks.lastIndex) TextPrimary else TextMuted, modifier = Modifier.size(16.dp))
                        }
                        IconButton(
                            onClick = { updateBlock(block.id) { it.copy(isVisible = !it.isVisible) } },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                if (block.isVisible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                                contentDescription = "Pokaż/Ukryj",
                                tint = if (block.isVisible) NeonZostaje else TextMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        IconButton(
                            onClick = { duplicateBlock(index) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Duplikuj blok", tint = NeonB25, modifier = Modifier.size(15.dp))
                        }
                        IconButton(
                            onClick = { deleteBlock(block.id) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "Usuń blok", tint = NeonError, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                if (isSelected) {
                    HorizontalDivider(color = BorderDark, thickness = 1.dp)
                    BlockPropertiesEditor(
                        block = block,
                        draft = draft,
                        printerConfig = printerConfig,
                        serialPreviewIndex = serialPreviewIndex,
                        onUpdateBlock = { updated -> updateBlock(block.id) { updated } }
                    )
                }
            }
        }
    }
}

@Composable
private fun BlockPropertiesEditor(
    block: LabelBlock,
    draft: PrintLabelDraft,
    printerConfig: ZebraPrinterConfig,
    serialPreviewIndex: Int,
    onUpdateBlock: (LabelBlock) -> Unit
) {
    when (block.type) {
        LabelBlockType.BARCODE -> {
            val resolvedPreviewData = ZebraZplService.resolveTokens(
                template = block.barcodeData,
                draft = draft,
                useUtf8Polish = printerConfig.useUtf8Polish,
                serialSeqOverride = serialPreviewIndex
            )
            val validation = BarcodeEncoder.validateBarcodePayload(
                symbology = block.barcodeSymbology,
                rawValue = resolvedPreviewData,
                labelWidthMm = printerConfig.labelWidthMm,
                dpi = printerConfig.dpi,
                moduleWidth = block.barcodeModuleWidth
            )

            Text("TYP KODU KRESKOWEGO (ZPL II)", color = NeonZostaje, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                BarcodeSymbology.entries.forEach { sym ->
                    val sel = block.barcodeSymbology == sym
                    Column(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (sel) NeonZostaje.copy(alpha = 0.2f) else SurfaceDark)
                            .border(1.dp, if (sel) NeonZostaje else BorderDark, RoundedCornerShape(9.dp))
                            .clickable { onUpdateBlock(block.copy(barcodeSymbology = sym)) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(sym.title, color = if (sel) NeonZostaje else TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Text(sym.zplCommand, color = TextMuted, fontFamily = JetBrainsMonoFontFamily, fontSize = 8.sp)
                    }
                }
            }

            Text(
                text = block.barcodeSymbology.description,
                color = TextSecondary,
                fontSize = 10.sp
            )

            OutlinedTextField(
                value = block.secondaryLabel,
                onValueChange = { onUpdateBlock(block.copy(secondaryLabel = it)) },
                label = { Text("Tytuł nad kodem (opcjonalny)", fontSize = 10.5.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = darkFieldColors()
            )

            OutlinedTextField(
                value = block.barcodeData,
                onValueChange = { onUpdateBlock(block.copy(barcodeData = it)) },
                label = { Text("Dowolna treść / wartość kodu kreskowego", fontSize = 10.5.sp) },
                placeholder = { Text("np. 5901234567893 lub REG-{{SEQ}}", color = TextMuted, fontSize = 10.5.sp) },
                singleLine = block.barcodeSymbology != BarcodeSymbology.PDF417 && block.barcodeSymbology != BarcodeSymbology.QR_CODE,
                textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 12.sp),
                modifier = Modifier.fillMaxWidth(),
                colors = darkFieldColors()
            )

            // Wstawianie zmiennych dynamicznych do treści kodu
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                variableTokens.forEach { (token, shortLabel) ->
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(SurfaceDark)
                            .border(1.dp, NeonB25.copy(alpha = 0.5f), RoundedCornerShape(7.dp))
                            .clickable {
                                val nextData = if (block.barcodeData == "{{AWB}}" && token != "{{AWB}}") token else "${block.barcodeData}$token"
                                onUpdateBlock(block.copy(barcodeData = nextData))
                            }
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("+$shortLabel", color = NeonB25, fontFamily = JetBrainsMonoFontFamily, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Szybkie szablony przemysłowe treści kodu
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                barcodeContentPresets.forEach { (title, sample) ->
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(SurfaceDark)
                            .border(1.dp, BorderDark, RoundedCornerShape(7.dp))
                            .clickable { onUpdateBlock(block.copy(barcodeData = sample)) }
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Wzór: $title", color = TextSecondary, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // Status walidacji & czytelności skanera
            val valColor = when {
                !validation.isValid -> NeonError
                validation.isDensityWarning -> NeonWc
                else -> NeonZostaje
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(valColor.copy(alpha = 0.14f))
                    .border(1.dp, valColor.copy(alpha = 0.55f), RoundedCornerShape(9.dp))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(
                        if (validation.isValid && !validation.isDensityWarning) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                        contentDescription = null,
                        tint = valColor,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(validation.statusMessage, color = valColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                if (validation.suggestedFixValue != null && validation.suggestedFixValue != resolvedPreviewData) {
                    OutlinedButton(
                        onClick = { onUpdateBlock(block.copy(barcodeData = validation.suggestedFixValue)) },
                        modifier = Modifier.heightIn(min = 48.dp),
                        border = BorderStroke(1.dp, valColor),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Filled.AutoFixHigh, contentDescription = null, tint = valColor, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("NAPRAW / ZASTOSUJ: ${validation.suggestedFixValue}", color = valColor, fontFamily = JetBrainsMonoFontFamily, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Wyrównanie + Suwaki wysokości & grubości modułu
            AlignSelectorRow(block.align) { onUpdateBlock(block.copy(align = it)) }

            if (!block.barcodeSymbology.is2D) {
                Text("Wysokość pasków: ${block.barcodeHeightDots} dots", color = TextPrimary, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
                Slider(
                    value = block.barcodeHeightDots.toFloat(),
                    onValueChange = { onUpdateBlock(block.copy(barcodeHeightDots = it.roundToInt())) },
                    valueRange = 60f..240f,
                    colors = SliderDefaults.colors(thumbColor = NeonZostaje, activeTrackColor = NeonZostaje)
                )
            }

            val modMin = if (block.barcodeSymbology.is2D) 3f else 1f
            val modMax = if (block.barcodeSymbology.is2D) 10f else 6f
            Text(
                text = if (block.barcodeSymbology.is2D) "Powiększenie modułu 2D: ${block.barcodeModuleWidth}×"
                else "Grubość modułu X (^BY): ${block.barcodeModuleWidth} dots",
                color = TextPrimary,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium
            )
            Slider(
                value = block.barcodeModuleWidth.toFloat().coerceIn(modMin, modMax),
                onValueChange = { onUpdateBlock(block.copy(barcodeModuleWidth = it.roundToInt())) },
                valueRange = modMin..modMax,
                steps = (modMax - modMin).toInt().coerceAtLeast(1) - 1,
                colors = SliderDefaults.colors(thumbColor = NeonB25, activeTrackColor = NeonB25)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clickable { onUpdateBlock(block.copy(barcodeShowHumanText = !block.barcodeShowHumanText)) },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Czytelny podpis tekstowy pod kodem", color = TextPrimary, fontSize = 11.sp)
                Switch(
                    checked = block.barcodeShowHumanText,
                    onCheckedChange = { onUpdateBlock(block.copy(barcodeShowHumanText = it)) },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF041710), checkedTrackColor = NeonZostaje)
                )
            }

            if (!block.barcodeSymbology.is2D) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clickable { onUpdateBlock(block.copy(barcodeBearerFrame = !block.barcodeBearerFrame)) },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Ramka transportowa wokół kodu (Bearer)", color = TextPrimary, fontSize = 11.sp)
                    Switch(
                        checked = block.barcodeBearerFrame,
                        onCheckedChange = { onUpdateBlock(block.copy(barcodeBearerFrame = it)) },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF041710), checkedTrackColor = NeonB25)
                    )
                }
            }
        }

        LabelBlockType.HEADER_BANNER -> {
            OutlinedTextField(
                value = block.text,
                onValueChange = { onUpdateBlock(block.copy(text = it)) },
                label = { Text("Tekst banera / nagłówka", fontSize = 10.5.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = darkFieldColors()
            )
            TokenInsertRow(block.text) { onUpdateBlock(block.copy(text = it)) }

            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                BannerVisualStyle.entries.forEach { st ->
                    val sel = block.bannerStyle == st
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (sel) NeonB25.copy(alpha = 0.2f) else SurfaceDark)
                            .border(1.dp, if (sel) NeonB25 else BorderDark, RoundedCornerShape(8.dp))
                            .clickable { onUpdateBlock(block.copy(bannerStyle = st)) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(st.label, color = if (sel) NeonB25 else TextSecondary, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            FontSizeSelectorRow(block.fontSize) { onUpdateBlock(block.copy(fontSize = it)) }
            AlignSelectorRow(block.align) { onUpdateBlock(block.copy(align = it)) }
        }

        LabelBlockType.TEXT -> {
            OutlinedTextField(
                value = block.text,
                onValueChange = { onUpdateBlock(block.copy(text = it)) },
                label = { Text("Treść bloku tekstowego", fontSize = 10.5.sp) },
                maxLines = 3,
                modifier = Modifier.fillMaxWidth(),
                colors = darkFieldColors()
            )
            TokenInsertRow(block.text) { onUpdateBlock(block.copy(text = it)) }
            FontSizeSelectorRow(block.fontSize) { onUpdateBlock(block.copy(fontSize = it)) }
            AlignSelectorRow(block.align) { onUpdateBlock(block.copy(align = it)) }
        }

        LabelBlockType.KEY_VALUE_ROW -> {
            val rightParts = block.secondaryValue.split("|", limit = 2)
            val rTitle = rightParts.getOrNull(0)?.trim().orEmpty()
            val rValue = rightParts.getOrNull(1)?.trim().orEmpty()

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = block.text,
                    onValueChange = { onUpdateBlock(block.copy(text = it)) },
                    label = { Text("Lewy tytuł", fontSize = 10.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    colors = darkFieldColors()
                )
                OutlinedTextField(
                    value = block.secondaryLabel,
                    onValueChange = { onUpdateBlock(block.copy(secondaryLabel = it)) },
                    label = { Text("Lewa wartość", fontSize = 10.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    colors = darkFieldColors()
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = rTitle,
                    onValueChange = { newTitle -> onUpdateBlock(block.copy(secondaryValue = "$newTitle | $rValue")) },
                    label = { Text("Prawy tytuł", fontSize = 10.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    colors = darkFieldColors()
                )
                OutlinedTextField(
                    value = rValue,
                    onValueChange = { newVal -> onUpdateBlock(block.copy(secondaryValue = "$rTitle | $newVal")) },
                    label = { Text("Prawa wartość", fontSize = 10.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    colors = darkFieldColors()
                )
            }
        }

        LabelBlockType.DIVIDER -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clickable { onUpdateBlock(block.copy(isHazardStrip = !block.isHazardStrip)) },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Tryb paska ostrzegawczego (Zebra)", color = TextPrimary, fontSize = 11.sp)
                Switch(
                    checked = block.isHazardStrip,
                    onCheckedChange = { onUpdateBlock(block.copy(isHazardStrip = it)) },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF041710), checkedTrackColor = NeonWc)
                )
            }
            if (block.isHazardStrip) {
                OutlinedTextField(
                    value = block.text,
                    onValueChange = { onUpdateBlock(block.copy(text = it)) },
                    label = { Text("Tekst na pasku ostrzegawczym", fontSize = 10.5.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = darkFieldColors()
                )
            } else {
                Text("Grubość linii: ${block.dividerThicknessDots} dots", color = TextPrimary, fontSize = 10.5.sp)
                Slider(
                    value = block.dividerThicknessDots.toFloat(),
                    onValueChange = { onUpdateBlock(block.copy(dividerThicknessDots = it.roundToInt())) },
                    valueRange = 2f..10f,
                    steps = 7,
                    colors = SliderDefaults.colors(thumbColor = NeonB25, activeTrackColor = NeonB25)
                )
            }
        }
    }
}

@Composable
private fun TokenInsertRow(current: String, onUpdate: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        variableTokens.forEach { (token, lbl) ->
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(SurfaceDark)
                    .border(1.dp, BorderDark, RoundedCornerShape(7.dp))
                    .clickable { onUpdate(if (current.isBlank()) token else "$current $token") }
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("+$lbl", color = NeonB25, fontFamily = JetBrainsMonoFontFamily, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun AlignSelectorRow(current: LabelTextAlign, onSelect: (LabelTextAlign) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        LabelTextAlign.entries.forEach { align ->
            val sel = current == align
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (sel) NeonB25.copy(alpha = 0.2f) else SurfaceDark)
                    .border(1.dp, if (sel) NeonB25 else BorderDark, RoundedCornerShape(8.dp))
                    .clickable { onSelect(align) },
                contentAlignment = Alignment.Center
            ) {
                Text("Wyrównaj: ${align.label}", color = if (sel) NeonB25 else TextSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun FontSizeSelectorRow(current: LabelFontSize, onSelect: (LabelFontSize) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
        LabelFontSize.entries.forEach { sz ->
            val sel = current == sz
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (sel) NeonZostaje.copy(alpha = 0.2f) else SurfaceDark)
                    .border(1.dp, if (sel) NeonZostaje else BorderDark, RoundedCornerShape(8.dp))
                    .clickable { onSelect(sz) },
                contentAlignment = Alignment.Center
            ) {
                Text(sz.label, color = if (sel) NeonZostaje else TextSecondary, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun darkFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    focusedBorderColor = NeonB25,
    unfocusedBorderColor = BorderDark,
    focusedContainerColor = SurfaceDark,
    unfocusedContainerColor = SurfaceDark
)
