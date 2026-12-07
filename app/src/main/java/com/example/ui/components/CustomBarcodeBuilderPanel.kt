package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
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
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonB25
import com.example.ui.theme.NeonError
import com.example.ui.theme.NeonPaton
import com.example.ui.theme.NeonZostaje
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceDarkElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

val variableTokens: List<Pair<String, String>> = listOf(
    "{{AWB}}" to "AWB",
    "{{SECTOR}}" to "Sektor",
    "{{CARRIER}}" to "Kurier",
    "{{COLLI}}" to "Sztuki",
    "{{WEIGHT}}" to "Waga",
    "{{TIME}}" to "Czas",
    "{{OPERATOR}}" to "Operator",
    "{{NOTE}}" to "Uwagi",
    "{{SEQ}}" to "Seria"
)

val barcodeContentPresets: List<Pair<String, String>> = listOf(
    "AWB" to "{{AWB}}",
    "GS1 / Sektor" to "{{CARRIER}}|{{AWB}}|{{SECTOR}}",
    "Pełny WMS" to "WMS|{{AWB}}|{{SECTOR}}|{{COLLI}}|{{WEIGHT}}",
    "Seria" to "{{AWB}}-{{SEQ}}"
)

@Composable
fun darkFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    focusedBorderColor = NeonB25,
    unfocusedBorderColor = TextSecondary.copy(alpha = 0.35f),
    focusedLabelColor = NeonB25,
    unfocusedLabelColor = TextSecondary,
    cursorColor = NeonB25
)

@Composable
fun CustomBarcodeBuilderPanel(
    draft: PrintLabelDraft,
    config: ZebraPrinterConfig,
    selectedBlockId: String?,
    previewSerialIndex: Int,
    onSelectBlock: (String?) -> Unit,
    onUpdateDraft: (PrintLabelDraft) -> Unit
) {
    val design = draft.customDesign

    fun updateDesign(transform: (CustomLabelDesign) -> CustomLabelDesign) {
        onUpdateDraft(draft.copy(customDesign = transform(design)))
    }

    fun updateBlock(blockId: String, transform: (LabelBlock) -> LabelBlock) {
        updateDesign { cur ->
            cur.copy(blocks = cur.blocks.map { if (it.id == blockId) transform(it) else it })
        }
    }

    fun addBlock(type: LabelBlockType) {
        val newId = "blk_${System.currentTimeMillis()}_${design.blocks.size}"
        val newBlock = when (type) {
            LabelBlockType.HEADER_BANNER -> LabelBlock(
                id = newId,
                type = LabelBlockType.HEADER_BANNER,
                text = "{{SECTOR}}",
                align = LabelTextAlign.CENTER,
                fontSize = LabelFontSize.L,
                bannerStyle = BannerVisualStyle.INVERTED_SOLID
            )
            LabelBlockType.BARCODE -> LabelBlock(
                id = newId,
                type = LabelBlockType.BARCODE,
                secondaryLabel = "NOWY KOD",
                barcodeSymbology = BarcodeSymbology.CODE_128,
                barcodeData = "{{AWB}}"
            )
            LabelBlockType.TEXT -> LabelBlock(
                id = newId,
                type = LabelBlockType.TEXT,
                text = "OPIS: {{NOTE}}",
                fontSize = LabelFontSize.S
            )
            LabelBlockType.KEY_VALUE_ROW -> LabelBlock(
                id = newId,
                type = LabelBlockType.KEY_VALUE_ROW,
                text = "COLLI",
                secondaryLabel = "{{COLLI}}",
                secondaryValue = "WAGA | {{WEIGHT}}"
            )
            LabelBlockType.DIVIDER -> LabelBlock(
                id = newId,
                type = LabelBlockType.DIVIDER,
                dividerThicknessDots = 3
            )
        }
        updateDesign { cur -> cur.copy(blocks = cur.blocks + newBlock) }
        onSelectBlock(newId)
    }

    fun moveBlock(index: Int, delta: Int) {
        val target = index + delta
        if (index !in design.blocks.indices || target !in design.blocks.indices) return
        val mutable = design.blocks.toMutableList()
        val moved = mutable.removeAt(index)
        mutable.add(target, moved)
        updateDesign { it.copy(blocks = mutable) }
    }

    fun duplicateBlock(index: Int) {
        val src = design.blocks.getOrNull(index) ?: return
        val copyId = "blk_${System.currentTimeMillis()}_cp"
        val mutable = design.blocks.toMutableList()
        mutable.add(index + 1, src.copy(id = copyId))
        updateDesign { it.copy(blocks = mutable) }
        onSelectBlock(copyId)
    }

    fun deleteBlock(blockId: String) {
        updateDesign { cur -> cur.copy(blocks = cur.blocks.filterNot { it.id == blockId }) }
        if (selectedBlockId == blockId) onSelectBlock(null)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Border & Density settings
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceDarkElevated, RoundedCornerShape(12.dp))
                .border(1.dp, NeonB25.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("UKŁAD I RAMKA ETYKIETY", color = NeonB25, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LabelBorderStyle.entries.forEach { st ->
                    val sel = design.borderStyle == st
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (sel) NeonB25.copy(alpha = 0.22f) else SurfaceDark)
                            .border(1.dp, if (sel) NeonB25 else TextSecondary.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
                            .clickable { updateDesign { it.copy(borderStyle = st) } }
                            .padding(horizontal = 9.dp, vertical = 6.dp)
                    ) {
                        Text(st.label, color = if (sel) NeonB25 else TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LabelDensityPreset.entries.forEach { dens ->
                    val sel = design.density == dens
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (sel) NeonZostaje.copy(alpha = 0.2f) else SurfaceDark)
                            .border(1.dp, if (sel) NeonZostaje else TextSecondary.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
                            .clickable { updateDesign { it.copy(density = dens) } }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(dens.label, color = if (sel) NeonZostaje else TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Add block bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LabelBlockType.entries.forEach { type ->
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(NeonB25.copy(alpha = 0.14f))
                        .border(1.dp, NeonB25.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                        .clickable { addBlock(type) }
                        .padding(horizontal = 9.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, tint = NeonB25, modifier = Modifier.size(13.dp))
                    Text(type.label, color = TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Blocks stack
        design.blocks.forEachIndexed { idx, block ->
            val selected = selectedBlockId == block.id
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (selected) SurfaceDarkElevated else SurfaceDark)
                    .border(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) NeonB25 else TextSecondary.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    .clickable { onSelectBlock(if (selected) null else block.id) }
                    .padding(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${idx + 1}. ${block.type.label}",
                            color = if (selected) NeonB25 else TextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        val summary = if (block.type == LabelBlockType.BARCODE) {
                            "${block.barcodeSymbology.title} • ${block.barcodeData}"
                        } else {
                            block.text.ifBlank { block.secondaryLabel }
                        }
                        if (summary.isNotBlank()) {
                            Text(
                                text = summary,
                                color = TextSecondary,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.5.sp,
                                maxLines = 1
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { updateBlock(block.id) { it.copy(isVisible = !it.isVisible) } },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                if (block.isVisible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                                contentDescription = "Widoczność bloku",
                                tint = if (block.isVisible) NeonZostaje else TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        IconButton(
                            onClick = { moveBlock(idx, -1) },
                            enabled = idx > 0,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Filled.ArrowUpward, contentDescription = "Przesuń w górę", tint = TextSecondary, modifier = Modifier.size(16.dp))
                        }
                        IconButton(
                            onClick = { moveBlock(idx, 1) },
                            enabled = idx < design.blocks.lastIndex,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Filled.ArrowDownward, contentDescription = "Przesuń w dół", tint = TextSecondary, modifier = Modifier.size(16.dp))
                        }
                        IconButton(
                            onClick = { duplicateBlock(idx) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Duplikuj blok", tint = TextSecondary, modifier = Modifier.size(15.dp))
                        }
                        IconButton(
                            onClick = { deleteBlock(block.id) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "Usuń blok", tint = NeonError, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                if (selected) {
                    Spacer(modifier = Modifier.height(8.dp))
                    BlockPropertiesEditor(
                        block = block,
                        draft = draft,
                        config = config,
                        previewSerialIndex = previewSerialIndex,
                        onUpdateBlock = { updated -> updateBlock(block.id) { updated } }
                    )
                }
            }
        }
    }
}

@Composable
fun BlockPropertiesEditor(
    block: LabelBlock,
    draft: PrintLabelDraft,
    config: ZebraPrinterConfig,
    previewSerialIndex: Int,
    onUpdateBlock: (LabelBlock) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (block.type) {
            LabelBlockType.HEADER_BANNER, LabelBlockType.TEXT -> {
                OutlinedTextField(
                    value = block.text,
                    onValueChange = { onUpdateBlock(block.copy(text = it)) },
                    label = { Text("Treść bloku (obsługuje zmienne {{...}})", fontSize = 11.sp) },
                    colors = darkFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                TokenInsertRow(
                    current = block.text,
                    onInsert = { onUpdateBlock(block.copy(text = it)) }
                )
                FontSizeSelectorRow(
                    selected = block.fontSize,
                    onSelect = { onUpdateBlock(block.copy(fontSize = it)) }
                )
                AlignSelectorRow(
                    selected = block.align,
                    onSelect = { onUpdateBlock(block.copy(align = it)) }
                )
                if (block.type == LabelBlockType.HEADER_BANNER) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        BannerVisualStyle.entries.forEach { bs ->
                            val sel = block.bannerStyle == bs
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) NeonPaton.copy(alpha = 0.22f) else SurfaceDark)
                                    .border(1.dp, if (sel) NeonPaton else TextSecondary.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
                                    .clickable { onUpdateBlock(block.copy(bannerStyle = bs)) }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(bs.label, color = if (sel) NeonPaton else TextSecondary, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            LabelBlockType.BARCODE -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BarcodeSymbology.entries.forEach { sym ->
                        val sel = block.barcodeSymbology == sym
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (sel) NeonB25.copy(alpha = 0.22f) else SurfaceDark)
                                .border(1.dp, if (sel) NeonB25 else TextSecondary.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
                                .clickable { onUpdateBlock(block.copy(barcodeSymbology = sym)) }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Text(sym.title, color = if (sel) NeonB25 else TextSecondary, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                OutlinedTextField(
                    value = block.secondaryLabel,
                    onValueChange = { onUpdateBlock(block.copy(secondaryLabel = it)) },
                    label = { Text("Nagłówek nad kodem", fontSize = 11.sp) },
                    colors = darkFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = block.barcodeData,
                    onValueChange = { onUpdateBlock(block.copy(barcodeData = it)) },
                    label = { Text("Dane kodu kreskowego", fontSize = 11.sp) },
                    colors = darkFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                TokenInsertRow(
                    current = block.barcodeData,
                    onInsert = { onUpdateBlock(block.copy(barcodeData = it)) }
                )
                val resolvedVal = ZebraZplService.resolveTokens(
                    block.barcodeData,
                    draft,
                    config.useUtf8Polish,
                    if (draft.serialEnabled) previewSerialIndex + 1 else null,
                    if (draft.serialEnabled) draft.serialCount else null
                )
                val validation = BarcodeEncoder.validateBarcodePayload(
                    symbology = block.barcodeSymbology,
                    data = resolvedVal,
                    moduleWidth = block.barcodeModuleWidth,
                    labelWidthMm = config.labelWidthMm,
                    dpi = config.dpi
                )
                Text(
                    text = validation.statusMessage,
                    color = if (!validation.isValid) NeonError else if (validation.isDensityWarning) NeonPaton else NeonZostaje,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Pokaż podpis pod kodem", color = TextPrimary, fontSize = 11.sp)
                    Switch(
                        checked = block.barcodeShowHumanText,
                        onCheckedChange = { onUpdateBlock(block.copy(barcodeShowHumanText = it)) }
                    )
                }
            }
            LabelBlockType.KEY_VALUE_ROW -> {
                OutlinedTextField(
                    value = block.text,
                    onValueChange = { onUpdateBlock(block.copy(text = it)) },
                    label = { Text("Lewa etykieta", fontSize = 11.sp) },
                    colors = darkFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = block.secondaryLabel,
                    onValueChange = { onUpdateBlock(block.copy(secondaryLabel = it)) },
                    label = { Text("Lewa wartość", fontSize = 11.sp) },
                    colors = darkFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = block.secondaryValue,
                    onValueChange = { onUpdateBlock(block.copy(secondaryValue = it)) },
                    label = { Text("Prawa kolumna (Etykieta | Wartość)", fontSize = 11.sp) },
                    colors = darkFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }
            LabelBlockType.DIVIDER -> {
                Text(
                    text = "Grubość linii: ${block.dividerThicknessDots} px",
                    color = TextSecondary,
                    fontSize = 11.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(2, 3, 5, 8).forEach { th ->
                        val sel = block.dividerThicknessDots == th
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (sel) NeonB25.copy(alpha = 0.22f) else SurfaceDark)
                                .border(1.dp, if (sel) NeonB25 else TextSecondary.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
                                .clickable { onUpdateBlock(block.copy(dividerThicknessDots = th)) }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("${th}px", color = if (sel) NeonB25 else TextSecondary, fontSize = 10.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FontSizeSelectorRow(
    selected: LabelFontSize,
    onSelect: (LabelFontSize) -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        LabelFontSize.entries.forEach { sz ->
            val sel = selected == sz
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (sel) NeonB25.copy(alpha = 0.22f) else SurfaceDark)
                    .border(1.dp, if (sel) NeonB25 else TextSecondary.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
                    .clickable { onSelect(sz) }
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(sz.label, color = if (sel) NeonB25 else TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun AlignSelectorRow(
    selected: LabelTextAlign,
    onSelect: (LabelTextAlign) -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        LabelTextAlign.entries.forEach { al ->
            val sel = selected == al
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (sel) NeonB25.copy(alpha = 0.22f) else SurfaceDark)
                    .border(1.dp, if (sel) NeonB25 else TextSecondary.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
                    .clickable { onSelect(al) }
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(al.label, color = if (sel) NeonB25 else TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun TokenInsertRow(
    current: String,
    onInsert: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        variableTokens.forEach { (token, label) ->
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(NeonB25.copy(alpha = 0.12f))
                    .border(1.dp, NeonB25.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                    .clickable {
                        val next = if (current.isBlank()) token else "$current $token"
                        onInsert(next)
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text("+$label", color = NeonB25, fontFamily = JetBrainsMonoFontFamily, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
