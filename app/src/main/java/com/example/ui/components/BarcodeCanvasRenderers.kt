package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BannerVisualStyle
import com.example.data.LabelBlock
import com.example.data.LabelBlockType
import com.example.data.LabelBorderStyle
import com.example.data.LabelTextAlign
import com.example.data.PrintLabelDraft
import com.example.data.ZebraPrinterConfig
import com.example.service.BarcodeEncoder
import com.example.service.BarcodeSymbology
import com.example.service.ZebraZplService
import com.example.ui.theme.BorderDark
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonB25
import com.example.ui.theme.SpaceGroteskFontFamily

private val CustomThermalPaper = Color(0xFFFDFEFE)
private val CustomThermalInk = Color(0xFF0A0D14)
private val CustomThermalMuted = Color(0xFF475569)

/**
 * Uniwersalny renderer kodów kreskowych 1D (Code 128, Code 39, EAN-13, ITF-14)
 * oraz 2D (QR, Data Matrix, PDF417) w oparciu o rzeczywiste kodowanie modułów.
 */
@Composable
fun StandardBarcodeCanvas(
    symbology: BarcodeSymbology,
    value: String,
    showHumanText: Boolean,
    bearerFrame: Boolean = false,
    align: LabelTextAlign = LabelTextAlign.CENTER,
    modifier: Modifier = Modifier
) {
    val sanitized = remember(symbology, value) {
        BarcodeEncoder.sanitizeForZpl(symbology, value)
    }

    val horizontalAlign = when (align) {
        LabelTextAlign.LEFT -> Alignment.Start
        LabelTextAlign.CENTER -> Alignment.CenterHorizontally
        LabelTextAlign.RIGHT -> Alignment.End
    }

    Column(
        modifier = modifier,
        horizontalAlignment = horizontalAlign
    ) {
        if (symbology.is2D) {
            val matrix = remember(symbology, sanitized) {
                BarcodeEncoder.build2DMatrix(symbology, sanitized)
            }
            val boxModifier = when (symbology) {
                BarcodeSymbology.PDF417 -> Modifier
                    .fillMaxWidth(0.84f)
                    .height(42.dp)
                else -> Modifier.size(64.dp)
            }
            Canvas(modifier = boxModifier) {
                val rows = matrix.size
                val cols = matrix.firstOrNull()?.size ?: 1
                val cellW = size.width / cols.toFloat()
                val cellH = size.height / rows.toFloat()
                val squareCell = if (symbology == BarcodeSymbology.PDF417) null else size.minDimension / maxOf(rows, cols).toFloat()
                for (r in 0 until rows) {
                    for (c in 0 until cols) {
                        if (matrix[r][c]) {
                            val w = squareCell ?: cellW
                            val h = squareCell ?: cellH
                            drawRect(
                                color = CustomThermalInk,
                                topLeft = Offset(c * w, r * h),
                                size = Size(w + 0.3f, h + 0.3f)
                            )
                        }
                    }
                }
            }
        } else {
            val runs = remember(symbology, sanitized) {
                BarcodeEncoder.encode1DBars(symbology, sanitized)
            }
            val containerModifier = if (bearerFrame) {
                Modifier
                    .fillMaxWidth()
                    .border(2.5.dp, CustomThermalInk)
                    .padding(horizontal = 4.dp, vertical = 4.dp)
            } else {
                Modifier.fillMaxWidth()
            }
            Box(modifier = containerModifier) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                ) {
                    val quietZone = size.width * 0.04f
                    val drawWidth = (size.width - quietZone * 2f).coerceAtLeast(1f)
                    val totalUnits = runs.sum().coerceAtLeast(1).toFloat()
                    val unitW = drawWidth / totalUnits
                    var x = quietZone
                    runs.forEachIndexed { idx, units ->
                        val w = units * unitW
                        if (idx % 2 == 0) {
                            drawRect(
                                color = CustomThermalInk,
                                topLeft = Offset(x, 0f),
                                size = Size(w, size.height)
                            )
                        }
                        x += w
                    }
                }
            }
        }

        if (showHumanText) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = sanitized,
                color = CustomThermalInk,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 8.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = when (align) {
                    LabelTextAlign.LEFT -> TextAlign.Start
                    LabelTextAlign.CENTER -> TextAlign.Center
                    LabelTextAlign.RIGHT -> TextAlign.End
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * Podgląd WYSIWYG własnego projektu blokowego etykiety.
 */
@Composable
fun CustomDesignLabelPreview(
    draft: PrintLabelDraft,
    printerConfig: ZebraPrinterConfig,
    serialIterationIndex: Int = 0,
    selectedBlockId: String? = null,
    onSelectBlock: ((String) -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val design = draft.customDesign
    val aspectRatio = (printerConfig.labelWidthMm.toFloat() / printerConfig.labelHeightMm.coerceAtLeast(40).toFloat())
        .coerceIn(0.55f, 2.2f)
    val marginDp = (design.marginDots / 4.5f).coerceIn(3f, 12f).dp
    val gapDp = (design.density.spacingDots / 3f).coerceIn(2f, 8f).dp

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        color = CustomThermalPaper,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.5.dp, BorderDark),
        shadowElevation = 8.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(marginDp)
        ) {
            // Siatka mm + Styl ramki zewnętrznej
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (design.showGridInPreview) {
                    val step = 12.dp.toPx()
                    var gx = step
                    while (gx < size.width) {
                        drawLine(CustomThermalInk.copy(alpha = 0.08f), Offset(gx, 0f), Offset(gx, size.height), 0.7.dp.toPx())
                        gx += step
                    }
                    var gy = step
                    while (gy < size.height) {
                        drawLine(CustomThermalInk.copy(alpha = 0.08f), Offset(0f, gy), Offset(size.width, gy), 0.7.dp.toPx())
                        gy += step
                    }
                }

                val strokeThin = 1.2.dp.toPx()
                val strokeThick = 2.dp.toPx()
                when (design.borderStyle) {
                    LabelBorderStyle.NONE -> Unit
                    LabelBorderStyle.THIN -> {
                        drawRect(CustomThermalInk, style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeThin))
                    }
                    LabelBorderStyle.DOUBLE -> {
                        drawRect(CustomThermalInk, style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeThick))
                        val inset = 3.5.dp.toPx()
                        drawRect(
                            CustomThermalInk,
                            topLeft = Offset(inset, inset),
                            size = Size(size.width - inset * 2, size.height - inset * 2),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
                        )
                    }
                    LabelBorderStyle.CORNERS_ONLY -> {
                        val m = 12.dp.toPx()
                        drawLine(CustomThermalInk, Offset(0f, 0f), Offset(m, 0f), strokeThick)
                        drawLine(CustomThermalInk, Offset(0f, 0f), Offset(0f, m), strokeThick)
                        drawLine(CustomThermalInk, Offset(size.width, 0f), Offset(size.width - m, 0f), strokeThick)
                        drawLine(CustomThermalInk, Offset(size.width, 0f), Offset(size.width, m), strokeThick)
                        drawLine(CustomThermalInk, Offset(0f, size.height), Offset(m, size.height), strokeThick)
                        drawLine(CustomThermalInk, Offset(0f, size.height), Offset(0f, size.height - m), strokeThick)
                        drawLine(CustomThermalInk, Offset(size.width, size.height), Offset(size.width - m, size.height), strokeThick)
                        drawLine(CustomThermalInk, Offset(size.width, size.height), Offset(size.width, size.height - m), strokeThick)
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(gapDp)
            ) {
                design.blocks.filter { it.isVisible }.forEach { block ->
                    val isSelected = selectedBlockId == block.id
                    val blockWrapperModifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (isSelected) {
                                Modifier
                                    .border(1.5.dp, NeonB25, RoundedCornerShape(3.dp))
                                    .padding(2.dp)
                            } else {
                                Modifier
                            }
                        )
                        .then(
                            if (onSelectBlock != null) {
                                Modifier.clickable { onSelectBlock(block.id) }
                            } else {
                                Modifier
                            }
                        )

                    Box(modifier = blockWrapperModifier) {
                        RenderPreviewBlock(
                            block = block,
                            draft = draft,
                            serialIterationIndex = serialIterationIndex
                        )
                    }
                }
            }

            // Etykietka formatu w lewym dolnym rogu + przycisk powiększenia w prawym dolnym
            Text(
                text = "${printerConfig.labelWidthMm}×${printerConfig.labelHeightMm} • ${printerConfig.dpi}DPI" +
                    if (printerConfig.invertOrientation) " • 180°" else "",
                color = CustomThermalMuted,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 6.5.sp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            )

            if (onClick != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .background(CustomThermalInk.copy(alpha = 0.78f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(Icons.Filled.ZoomIn, contentDescription = "Powiększ podgląd", tint = CustomThermalPaper, modifier = Modifier.size(10.dp))
                        Text("POWIĘKSZ", color = CustomThermalPaper, fontSize = 6.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun RenderPreviewBlock(
    block: LabelBlock,
    draft: PrintLabelDraft,
    serialIterationIndex: Int
) {
    val textAlign = when (block.align) {
        LabelTextAlign.LEFT -> TextAlign.Start
        LabelTextAlign.CENTER -> TextAlign.Center
        LabelTextAlign.RIGHT -> TextAlign.End
    }

    when (block.type) {
        LabelBlockType.HEADER_BANNER -> {
            val txt = ZebraZplService.resolveTokens(
                template = block.text.ifBlank { "NAGŁÓWEK" },
                draft = draft,
                useUtf8Polish = true,
                serialSeqOverride = serialIterationIndex
            )
            when (block.bannerStyle) {
                BannerVisualStyle.INVERTED_SOLID -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(CustomThermalInk)
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = txt,
                            color = CustomThermalPaper,
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = block.fontSize.previewSp.sp,
                            textAlign = textAlign,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                BannerVisualStyle.BORDERED_BOX -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.2.dp, CustomThermalInk)
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = txt,
                            color = CustomThermalInk,
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = block.fontSize.previewSp.sp,
                            textAlign = textAlign,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                BannerVisualStyle.PLAIN_BOLD -> {
                    Text(
                        text = txt,
                        color = CustomThermalInk,
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = block.fontSize.previewSp.sp,
                        textAlign = textAlign,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        LabelBlockType.TEXT -> {
            val txt = ZebraZplService.resolveTokens(
                template = block.text,
                draft = draft,
                useUtf8Polish = true,
                serialSeqOverride = serialIterationIndex
            )
            Text(
                text = txt.ifBlank { "Tekst opisowy" },
                color = CustomThermalInk,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = block.fontSize.previewSp.sp,
                textAlign = textAlign,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }

        LabelBlockType.DIVIDER -> {
            if (block.isHazardStrip) {
                val txt = ZebraZplService.resolveTokens(
                    template = block.text.ifBlank { "!!! UWAGA !!!" },
                    draft = draft,
                    useUtf8Polish = true,
                    serialSeqOverride = serialIterationIndex
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(17.dp)
                        .border(1.dp, CustomThermalInk),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stripeW = 5.dp.toPx()
                        var x = -size.height
                        while (x < size.width + size.height) {
                            val p = Path().apply {
                                moveTo(x, size.height)
                                lineTo(x + stripeW, size.height)
                                lineTo(x + stripeW + size.height, 0f)
                                lineTo(x + size.height, 0f)
                                close()
                            }
                            drawPath(p, CustomThermalInk.copy(alpha = 0.16f))
                            x += stripeW * 2.2f
                        }
                    }
                    Text(
                        text = txt,
                        color = CustomThermalPaper,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 7.sp,
                        modifier = Modifier
                            .background(CustomThermalInk)
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
            } else {
                HorizontalDivider(
                    thickness = (block.dividerThicknessDots / 2f).coerceIn(1f, 4f).dp,
                    color = CustomThermalInk
                )
            }
        }

        LabelBlockType.KEY_VALUE_ROW -> {
            val leftTitle = ZebraZplService.resolveTokens(block.text, draft, true, serialSeqOverride = serialIterationIndex)
            val leftVal = ZebraZplService.resolveTokens(block.secondaryLabel, draft, true, serialSeqOverride = serialIterationIndex)
            val parts = block.secondaryValue.split("|", limit = 2)
            val rightTitle = ZebraZplService.resolveTokens(parts.getOrNull(0)?.trim().orEmpty(), draft, true, serialSeqOverride = serialIterationIndex)
            val rightVal = ZebraZplService.resolveTokens(parts.getOrNull(1)?.trim().orEmpty(), draft, true, serialSeqOverride = serialIterationIndex)
            val hasLeft = leftTitle.isNotBlank() || leftVal.isNotBlank()
            val hasRight = rightTitle.isNotBlank() || rightVal.isNotBlank()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (hasLeft) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .border(1.dp, CustomThermalInk)
                            .padding(horizontal = 5.dp, vertical = 2.5.dp)
                    ) {
                        if (leftTitle.isNotBlank()) {
                            Text(leftTitle, color = CustomThermalMuted, fontSize = 6.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        Text(leftVal.ifBlank { "—" }, color = CustomThermalInk, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 9.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (hasRight) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .border(1.dp, CustomThermalInk)
                            .padding(horizontal = 5.dp, vertical = 2.5.dp)
                    ) {
                        if (rightTitle.isNotBlank()) {
                            Text(rightTitle, color = CustomThermalMuted, fontSize = 6.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        Text(rightVal.ifBlank { "—" }, color = CustomThermalInk, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 9.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        LabelBlockType.BARCODE -> {
            val caption = ZebraZplService.resolveTokens(block.secondaryLabel, draft, true, serialSeqOverride = serialIterationIndex)
            val dataVal = ZebraZplService.resolveTokens(block.barcodeData.ifBlank { "{{AWB}}" }, draft, true, serialSeqOverride = serialIterationIndex)

            Column(modifier = Modifier.fillMaxWidth()) {
                if (caption.isNotBlank()) {
                    Text(
                        text = caption,
                        color = CustomThermalMuted,
                        fontSize = 6.5.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = textAlign,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                StandardBarcodeCanvas(
                    symbology = block.barcodeSymbology,
                    value = dataVal,
                    showHumanText = block.barcodeShowHumanText,
                    bearerFrame = block.barcodeBearerFrame,
                    align = block.align,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
