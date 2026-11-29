package com.example.service

import com.example.data.BannerVisualStyle
import com.example.data.LabelBarcodeType
import com.example.data.LabelBlock
import com.example.data.LabelBlockType
import com.example.data.LabelBorderStyle
import com.example.data.LabelLayoutStyle
import com.example.data.LabelTextAlign
import com.example.data.PrintLabelDraft
import com.example.data.ZebraPrinterConfig
import java.util.Locale
import kotlin.math.roundToInt

object ZebraZplService {

    private val polishCharMap = mapOf(
        'ą' to 'a', 'ć' to 'c', 'ę' to 'e', 'ł' to 'l', 'ń' to 'n',
        'ó' to 'o', 'ś' to 's', 'ź' to 'z', 'ż' to 'z',
        'Ą' to 'A', 'Ć' to 'C', 'Ę' to 'E', 'Ł' to 'L', 'Ń' to 'N',
        'Ó' to 'O', 'Ś' to 'S', 'Ź' to 'Z', 'Ż' to 'Z'
    )

    fun transliteratePolishAscii(input: String): String {
        if (input.isEmpty()) return input
        val sb = StringBuilder(input.length)
        for (ch in input) {
            sb.append(polishCharMap[ch] ?: ch)
        }
        return sb.toString()
    }

    fun sanitizeZplField(input: String, useUtf8Polish: Boolean): String {
        val noCtrl = input
            .replace("^", " ")
            .replace("~", " ")
            .replace("\r", " ")
            .replace("\n", " ")
            .trim()
        return if (useUtf8Polish) noCtrl else transliteratePolishAscii(noCtrl)
    }

    fun dotsWidth(config: ZebraPrinterConfig): Int {
        val dotsPerMm = if (config.dpi >= 300) 12 else 8
        return (config.labelWidthMm.coerceIn(40, 168) * dotsPerMm)
    }

    fun dotsHeight(config: ZebraPrinterConfig): Int {
        val dotsPerMm = if (config.dpi >= 300) 12 else 8
        return (config.labelHeightMm.coerceIn(40, 300) * dotsPerMm)
    }

    fun resolveTokens(
        template: String,
        draft: PrintLabelDraft,
        useUtf8Polish: Boolean,
        colliNumberOverride: Int? = null,
        serialSeqOverride: Int? = null
    ): String {
        val pieceIdx = colliNumberOverride ?: draft.colliIndex.coerceAtLeast(1)
        val pieceTotal = draft.colliTotal.coerceAtLeast(1)
        val safeAwb = sanitizeZplField(draft.awb.ifBlank { "BRAK-AWB" }, useUtf8Polish = false)
        val safeSector = sanitizeZplField(draft.sector.ifBlank { "BRAK" }, useUtf8Polish)
        val safeCarrier = sanitizeZplField(draft.carrier.ifBlank { "KURIER" }, useUtf8Polish)
        val safeHeader = sanitizeZplField(draft.headerText.ifBlank { "KAPIKLUSKA WMS" }, useUtf8Polish)
        val safeNote = sanitizeZplField(draft.note, useUtf8Polish)
        val safeLocation = sanitizeZplField(draft.locationSlot, useUtf8Polish)
        val safeRef = sanitizeZplField(draft.referenceCode, useUtf8Polish)
        val safeTime = sanitizeZplField(draft.timestamp.ifBlank { "TERAZ" }, useUtf8Polish)
        val safeOperator = sanitizeZplField(draft.operatorName, useUtf8Polish)
        val weightStr = draft.weightKg?.let { String.format(Locale.US, "%.1f kg", it) } ?: "---"
        val colliStr = "$pieceIdx/$pieceTotal szt."
        val flagsSummary = buildList {
            if (draft.isPriority) add("PRIORYTET")
            if (draft.isFragile) add("OSTROZNIE SZKLO")
        }.joinToString(" • ")
        val seqStr = BarcodeEncoder.formatSerialToken(
            start = draft.serialStart,
            step = draft.serialStep,
            iterationIndex = serialSeqOverride ?: 0,
            padDigits = draft.serialPadDigits
        )

        val resolved = template
            .replace("{{AWB}}", safeAwb)
            .replace("{{SECTOR}}", safeSector)
            .replace("{{CARRIER}}", safeCarrier)
            .replace("{{COLLI}}", colliStr)
            .replace("{{WEIGHT}}", weightStr)
            .replace("{{NOTE}}", safeNote)
            .replace("{{LOCATION}}", safeLocation)
            .replace("{{REF}}", safeRef)
            .replace("{{FLAGS}}", flagsSummary)
            .replace("{{TIME}}", safeTime)
            .replace("{{HEADER}}", safeHeader)
            .replace("{{OPERATOR}}", safeOperator)
            .replace("{{SEQ}}", seqStr)

        return if (useUtf8Polish) resolved else transliteratePolishAscii(resolved)
    }

    fun buildBatchZpl(draft: PrintLabelDraft, config: ZebraPrinterConfig): String {
        if (draft.useCustomRawZpl && draft.rawZplOverride.isNotBlank()) {
            val serialTotal = if (draft.serialEnabled) draft.serialCount.coerceIn(1, 200) else 1
            return if (serialTotal > 1) {
                (0 until serialTotal).joinToString(separator = "\n") { seqIdx ->
                    buildLabelZpl(draft = draft, config = config, colliNumberOverride = null, serialSeqOverride = seqIdx)
                }
            } else {
                buildLabelZpl(draft = draft, config = config, colliNumberOverride = null, serialSeqOverride = 0)
            }
        }

        if (draft.serialEnabled && draft.serialCount > 1) {
            val count = draft.serialCount.coerceIn(1, 200)
            return (0 until count).joinToString(separator = "\n") { seqIdx ->
                buildLabelZpl(draft = draft, config = config, colliNumberOverride = null, serialSeqOverride = seqIdx)
            }
        }

        val totalSeries = maxOf(1, draft.colliTotal)
        return if (draft.printAllMultiColliSeries && totalSeries > 1) {
            (1..totalSeries).joinToString(separator = "\n") { pieceIdx ->
                buildLabelZpl(draft = draft, config = config, colliNumberOverride = pieceIdx, serialSeqOverride = 0)
            }
        } else {
            buildLabelZpl(draft = draft, config = config, colliNumberOverride = null, serialSeqOverride = 0)
        }
    }

    fun buildMultiPackageBatchZpl(drafts: List<PrintLabelDraft>, config: ZebraPrinterConfig): String {
        return drafts.joinToString(separator = "\n") { item ->
            buildBatchZpl(item, config)
        }
    }

    fun buildLabelZpl(
        draft: PrintLabelDraft,
        config: ZebraPrinterConfig,
        colliNumberOverride: Int? = null,
        serialSeqOverride: Int? = null
    ): String {
        if (draft.useCustomRawZpl && draft.rawZplOverride.isNotBlank()) {
            return resolveTokens(
                template = draft.rawZplOverride,
                draft = draft,
                useUtf8Polish = config.useUtf8Polish,
                colliNumberOverride = colliNumberOverride,
                serialSeqOverride = serialSeqOverride
            )
        }

        if (draft.isCustomBlockMode) {
            return buildCustomDesignZpl(
                draft = draft,
                config = config,
                colliNumberOverride = colliNumberOverride,
                serialSeqOverride = serialSeqOverride
            )
        }

        val pieceIdx = colliNumberOverride ?: draft.colliIndex.coerceAtLeast(1)
        val pieceTotal = draft.colliTotal.coerceAtLeast(1)
        val safeAwb = sanitizeZplField(draft.awb.ifBlank { "BRAK-AWB" }, useUtf8Polish = false)
        val safeSector = sanitizeZplField(draft.sector.ifBlank { "BRAK" }, config.useUtf8Polish)
        val safeCarrier = sanitizeZplField(draft.carrier.ifBlank { "KURIER" }, config.useUtf8Polish)
        val safeHeader = sanitizeZplField(draft.headerText.ifBlank { "KAPIKLUSKA WMS" }, config.useUtf8Polish)
        val safeNote = sanitizeZplField(draft.note, config.useUtf8Polish)
        val safeRef = sanitizeZplField(draft.referenceCode, config.useUtf8Polish)
        val safeTime = sanitizeZplField(draft.timestamp, config.useUtf8Polish)
        val safeOperator = sanitizeZplField(draft.operatorName, config.useUtf8Polish)
        val weightStr = draft.weightKg?.let { String.format(Locale.US, "%.1f kg", it) } ?: "---"
        val colliStr = "$pieceIdx/$pieceTotal szt."
        val copies = draft.copies.coerceIn(1, 50)

        val pw = dotsWidth(config)   // 800 @ 100mm 203DPI, 1200 @ 100mm 300DPI
        val ll = dotsHeight(config)  // 1200 @ 150mm 203DPI, 1800 @ 150mm 300DPI
        val scaleX = pw / 800f
        val scaleY = ll / 1200f
        val scaleDpi = if (config.dpi >= 300) 1.5f else 1f

        fun sx(v: Int): Int = (v * scaleX).roundToInt().coerceAtLeast(1)
        fun sy(v: Int): Int = (v * scaleY).roundToInt().coerceAtLeast(1)

        val lx = config.offsetX.coerceIn(-150, 150)
        val ly = config.offsetY.coerceIn(-150, 150)
        val speed = config.printSpeed.coerceIn(2, 6)
        val darkness = config.darkness.coerceIn(0, 30)
        val margin = sx(24)
        val innerW = pw - (margin * 2)
        val strokeThin = sx(3).coerceAtLeast(2)
        val strokeFrame = sx(4).coerceAtLeast(3)

        val sb = StringBuilder()
        sb.appendLine("^XA")
        sb.appendLine(if (config.useUtf8Polish) "^CI28" else "^CI0")
        sb.appendLine("^PW$pw")
        sb.appendLine("^LL$ll")
        sb.appendLine("^LH$lx,$ly")
        sb.appendLine(if (config.invertOrientation) "^POI" else "^PON")
        sb.appendLine("^PR$speed")
        sb.appendLine("~SD$darkness")

        // Zewnętrzna ramka etykiety
        sb.appendLine("^FO$margin,${sy(24)}^GB$innerW,${ll - sy(48)},$strokeFrame^FS")

        // Górny pas nagłówka + Przewoźnik
        val headerY = sy(42)
        val carrierBoxW = sx(176)
        val carrierBoxX = pw - margin - sx(18) - carrierBoxW
        val headerTextW = if (draft.showCarrierBadge) (carrierBoxX - sx(54)) else (innerW - sx(32))
        sb.appendLine("^FO${sx(42)},$headerY^A0N,${sy(34)},${sx(32)}^FB$headerTextW,1,0,L^FD$safeHeader^FS")

        if (draft.showCarrierBadge) {
            val badgeH = sy(46)
            sb.appendLine("^FO$carrierBoxX,${sy(36)}^GB$carrierBoxW,$badgeH,$badgeH^FS")
            sb.appendLine("^FO$carrierBoxX,${sy(45)}^FR^A0N,${sy(30)},${sx(30)}^FB$carrierBoxW,1,0,C^FD$safeCarrier^FS")
        }
        sb.appendLine("^FO$margin,${sy(96)}^GB$innerW,$strokeThin,$strokeThin^FS")

        var cursorY = sy(110)

        // Opcjonalna belka ostrzegawcza (PRIORYTET / OSTROŻNIE SZKŁO)
        if (draft.isPriority || draft.isFragile) {
            val stripH = sy(44)
            val stripLabel = buildList {
                if (draft.isPriority) add("!!! PRIORYTET !!!")
                if (draft.isFragile) add("OSTROZNIE - SZKLO")
            }.joinToString("  •  ")
            sb.appendLine("^FO${sx(34)},$cursorY^GB${innerW - sx(20)},$stripH,$strokeThin^FS")
            sb.appendLine("^FO${sx(34)},${cursorY + sy(10)}^A0N,${sy(26)},${sx(26)}^FB${innerW - sx(20)},1,0,C^FD$stripLabel^FS")
            cursorY += stripH + sy(12)
        }

        // Wielki blok kontrastowy Sektora (zależny od wybranego stylu układu)
        if (draft.showSectorBanner) {
            val baseBannerH = when (draft.layoutStyle) {
                LabelLayoutStyle.EXPRESS_BOLD -> 238
                LabelLayoutStyle.PALLET_FULL -> 164
                LabelLayoutStyle.STANDARD -> 186
            }
            val bannerH = sy(baseBannerH)
            sb.appendLine("^FO$margin,$cursorY^GB$innerW,$bannerH,$bannerH^FS")
            val baseFont = when {
                draft.layoutStyle == LabelLayoutStyle.EXPRESS_BOLD && safeSector.length <= 5 -> 168
                safeSector.length <= 5 -> 132
                else -> 98
            }
            val fontH = sy(baseFont)
            val fontW = sx(baseFont)
            val topPad = cursorY + ((bannerH - fontH) / 2) + sy(6)
            sb.appendLine("^FO$margin,$topPad^FR^A0N,$fontH,$fontW^FB$innerW,1,0,C^FD$safeSector^FS")
            cursorY += bannerH + sy(18)
        } else {
            cursorY += sy(12)
        }

        // Sekcja AWB + Dynamicznie wycentrowany Code 128
        sb.appendLine("^FO${sx(42)},$cursorY^A0N,${sy(24)},${sx(24)}^FDNUMER PRZESYLKI AWB:^FS")
        cursorY += sy(28)
        val awbFontH = if (safeAwb.length > 16) sy(44) else sy(56)
        val awbFontW = if (safeAwb.length > 16) sx(40) else sx(52)
        sb.appendLine("^FO${sx(36)},$cursorY^A0N,$awbFontH,$awbFontW^FB${innerW - sx(24)},1,0,C^FD$safeAwb^FS")
        cursorY += awbFontH + sy(12)

        val has1D = draft.barcodeType == LabelBarcodeType.CODE128 ||
            draft.barcodeType == LabelBarcodeType.BOTH ||
            draft.barcodeType == LabelBarcodeType.CODE128_DATA_MATRIX
        val hasQr = draft.barcodeType == LabelBarcodeType.QR ||
            draft.barcodeType == LabelBarcodeType.BOTH
        val hasDataMatrix = draft.barcodeType == LabelBarcodeType.DATA_MATRIX ||
            draft.barcodeType == LabelBarcodeType.CODE128_DATA_MATRIX
        val has2D = hasQr || hasDataMatrix

        val cleanCode128Payload = BarcodeEncoder.sanitizeCode128(safeAwb)
        if (has1D) {
            val baseModule = when {
                cleanCode128Payload.length >= 18 -> 2
                cleanCode128Payload.length >= 12 -> 3
                else -> 4
            }
            val barModule = (baseModule * scaleDpi).roundToInt().coerceIn(2, 6)
            val barHeight = sy(if (draft.layoutStyle == LabelLayoutStyle.EXPRESS_BOLD) 160 else 184).coerceAtLeast(48)
            val approxModules = (cleanCode128Payload.length * 11) + 35
            val approxBarcodePx = approxModules * barModule
            val barcodeX = ((pw - approxBarcodePx) / 2).coerceIn(margin + sx(16), pw - margin - sx(180))
            sb.appendLine("^FO$barcodeX,$cursorY^BY$barModule,2.5,$barHeight^BCN,$barHeight,Y,N,N^FD$cleanCode128Payload^FS")
            cursorY += barHeight + sy(44)
        } else {
            cursorY += sy(14)
        }

        // Linia separująca sekcję danych paczki & 2D
        sb.appendLine("^FO$margin,$cursorY^GB$innerW,$strokeThin,$strokeThin^FS")
        cursorY += sy(18)

        val infoBoxWidth = if (has2D) sx(474) else (innerW - sx(36))
        val colliWeightStartY = cursorY

        if (draft.showColliBox) {
            val boxH = sy(88)
            sb.appendLine("^FO${sx(42)},$cursorY^GB$infoBoxWidth,$boxH,$strokeThin^FS")
            sb.appendLine("^FO${sx(56)},${cursorY + sy(10)}^A0N,${sy(22)},${sx(22)}^FDLICZBA SZTUK (COLLI)^FS")
            sb.appendLine("^FO${sx(56)},${cursorY + sy(38)}^A0N,${sy(40)},${sx(38)}^FD$colliStr^FS")
            cursorY += boxH + sy(12)
        }

        if (draft.showWeightBox) {
            val boxH = sy(88)
            sb.appendLine("^FO${sx(42)},$cursorY^GB$infoBoxWidth,$boxH,$strokeThin^FS")
            sb.appendLine("^FO${sx(56)},${cursorY + sy(10)}^A0N,${sy(22)},${sx(22)}^FDWAGA BRUTTO^FS")
            sb.appendLine("^FO${sx(56)},${cursorY + sy(38)}^A0N,${sy(40)},${sx(38)}^FD$weightStr^FS")
            cursorY += boxH + sy(12)
        }

        val compact2DFactor = minOf(1f, scaleY * 1.6f)
        if (hasQr) {
            val qrBaseMag = if (safeAwb.length > 16) 5 else 6
            val qrMag = (qrBaseMag * scaleDpi * compact2DFactor).roundToInt().coerceIn(3, 10)
            val qrX = if (!draft.showColliBox && !draft.showWeightBox) sx(320) else sx(546)
            sb.appendLine("^FO$qrX,$colliWeightStartY^BQN,2,$qrMag^FDQA,$safeAwb^FS")
            if (!draft.showColliBox && !draft.showWeightBox) {
                cursorY += sy(180)
            }
        } else if (hasDataMatrix) {
            val dmBaseMag = if (safeAwb.length > 16) 6 else 7
            val dmMag = (dmBaseMag * scaleDpi * compact2DFactor).roundToInt().coerceIn(4, 12)
            val dmX = if (!draft.showColliBox && !draft.showWeightBox) sx(330) else sx(556)
            sb.appendLine("^FO$dmX,$colliWeightStartY^BXN,$dmMag,200^FD$safeAwb^FS")
            if (!draft.showColliBox && !draft.showWeightBox) {
                cursorY += sy(160)
            }
        }

        // Dodatkowe pola logistyczne (Data i godzina + Nr Zlecenia)
        val showDateBox = draft.showTimestamp
        val dateStr = safeTime.ifBlank { "TERAZ" }
        if (showDateBox || safeRef.isNotBlank()) {
            val halfW = (innerW - sx(48)) / 2
            val slotH = sy(68)
            val slotY = maxOf(cursorY, colliWeightStartY + sy(196))
            if (showDateBox) {
                val dateW = if (safeRef.isNotBlank()) halfW else (innerW - sx(36))
                sb.appendLine("^FO${sx(42)},$slotY^GB$dateW,$slotH,$strokeThin^FS")
                sb.appendLine("^FO${sx(54)},${slotY + sy(8)}^A0N,${sy(20)},${sx(20)}^FDDATA I GODZINA^FS")
                sb.appendLine("^FO${sx(54)},${slotY + sy(32)}^A0N,${sy(28)},${sx(26)}^FB${dateW - sx(20)},1,0,L^FD$dateStr^FS")
            }
            if (safeRef.isNotBlank()) {
                val refX = if (showDateBox) sx(42) + halfW + sx(12) else sx(42)
                val refW = if (showDateBox) halfW else (innerW - sx(36))
                sb.appendLine("^FO$refX,$slotY^GB$refW,$slotH,$strokeThin^FS")
                sb.appendLine("^FO${refX + sx(12)},${slotY + sy(8)}^A0N,${sy(20)},${sx(20)}^FDZLECENIE / REF^FS")
                sb.appendLine("^FO${refX + sx(12)},${slotY + sy(32)}^A0N,${sy(28)},${sx(26)}^FB${refW - sx(20)},1,0,L^FD$safeRef^FS")
            }
        }

        // Stopka (Uwagi + Operator + Parametry)
        val footerTop = ll - sy(172)
        sb.appendLine("^FO$margin,$footerTop^GB$innerW,$strokeThin,$strokeThin^FS")

        if (safeNote.isNotBlank()) {
            sb.appendLine("^FO${sx(42)},${footerTop + sy(16)}^A0N,${sy(28)},${sx(26)}^FB${innerW - sx(36)},2,${sy(6)},L^FDUWAGI: $safeNote^FS")
        } else {
            sb.appendLine("^FO${sx(42)},${footerTop + sy(20)}^A0N,${sy(24)},${sx(24)}^FDETYKIETA SEKTOROWA KAPIKLUSKA WMS (${config.labelWidthMm}x${config.labelHeightMm}mm)^FS")
        }

        if (draft.showTimestamp) {
            val metaLine = buildString {
                if (safeOperator.isNotBlank()) append("OP: $safeOperator")
                if (isNotEmpty()) append("  |  ")
                append("${config.labelWidthMm}x${config.labelHeightMm}mm  |  ${config.dpi} DPI")
            }
            if (metaLine.isNotBlank()) {
                sb.appendLine("^FO${sx(42)},${ll - sy(64)}^A0N,${sy(24)},${sx(22)}^FB${innerW - sx(36)},1,0,L^FD$metaLine^FS")
            }
        }

        sb.appendLine("^PQ$copies,0,1,Y")
        sb.append("^XZ")
        return sb.toString()
    }

    /**
     * Silnik ZPL II dla Kreatora Blokowego (dowolne kody 1D/2D + edycja wyglądu bloków).
     */
    fun buildCustomDesignZpl(
        draft: PrintLabelDraft,
        config: ZebraPrinterConfig,
        colliNumberOverride: Int? = null,
        serialSeqOverride: Int? = null
    ): String {
        val design = draft.customDesign
        val pw = dotsWidth(config)
        val ll = dotsHeight(config)
        val scaleDpi = if (config.dpi >= 300) 1.5f else 1f
        val scaleX = pw / 800f
        val scaleY = ll / 1200f

        fun sx(v: Int): Int = (v * scaleX).roundToInt().coerceAtLeast(1)
        fun sy(v: Int): Int = (v * scaleY).roundToInt().coerceAtLeast(1)
        fun sd(v: Int): Int = (v * scaleDpi).roundToInt().coerceAtLeast(1)

        val lx = config.offsetX.coerceIn(-150, 150)
        val ly = config.offsetY.coerceIn(-150, 150)
        val speed = config.printSpeed.coerceIn(2, 6)
        val darkness = config.darkness.coerceIn(0, 30)
        val margin = sx(design.marginDots.coerceIn(8, 60))
        val innerW = (pw - margin * 2).coerceAtLeast(100)
        val contentPad = sx(14)
        val contentW = (innerW - contentPad * 2).coerceAtLeast(80)
        val strokeThin = sd(3).coerceAtLeast(2)
        val strokeThick = sd(5).coerceAtLeast(3)
        val blockGap = sy(design.density.spacingDots)
        val copies = draft.copies.coerceIn(1, 50)

        val sb = StringBuilder()
        sb.appendLine("^XA")
        sb.appendLine(if (config.useUtf8Polish) "^CI28" else "^CI0")
        sb.appendLine("^PW$pw")
        sb.appendLine("^LL$ll")
        sb.appendLine("^LH$lx,$ly")
        sb.appendLine(if (config.invertOrientation) "^POI" else "^PON")
        sb.appendLine("^PR$speed")
        sb.appendLine("~SD$darkness")

        // Zewnętrzna ramka etykiety wg wybranego stylu
        when (design.borderStyle) {
            LabelBorderStyle.NONE -> Unit
            LabelBorderStyle.THIN -> {
                sb.appendLine("^FO$margin,$margin^GB$innerW,${ll - margin * 2},$strokeThin^FS")
            }
            LabelBorderStyle.DOUBLE -> {
                sb.appendLine("^FO$margin,$margin^GB$innerW,${ll - margin * 2},$strokeThick^FS")
                val inset = sd(8)
                sb.appendLine("^FO${margin + inset},${margin + inset}^GB${innerW - inset * 2},${ll - (margin + inset) * 2},$strokeThin^FS")
            }
            LabelBorderStyle.CORNERS_ONLY -> {
                val mark = sx(44)
                val rightX = pw - margin - mark
                val botY = ll - margin - strokeThick
                sb.appendLine("^FO$margin,$margin^GB$mark,$strokeThick,$strokeThick^FS")
                sb.appendLine("^FO$margin,$margin^GB$strokeThick,$mark,$strokeThick^FS")
                sb.appendLine("^FO$rightX,$margin^GB$mark,$strokeThick,$strokeThick^FS")
                sb.appendLine("^FO${pw - margin - strokeThick},$margin^GB$strokeThick,$mark,$strokeThick^FS")
                sb.appendLine("^FO$margin,$botY^GB$mark,$strokeThick,$strokeThick^FS")
                sb.appendLine("^FO$margin,${ll - margin - mark}^GB$strokeThick,$mark,$strokeThick^FS")
                sb.appendLine("^FO$rightX,$botY^GB$mark,$strokeThick,$strokeThick^FS")
                sb.appendLine("^FO${pw - margin - strokeThick},${ll - margin - mark}^GB$strokeThick,$mark,$strokeThick^FS")
            }
        }

        var cursorY = margin + sy(16)
        val contentX = margin + contentPad

        design.blocks.filter { it.isVisible }.forEach { block ->
            if (cursorY >= ll - margin - sy(24)) return@forEach

            when (block.type) {
                LabelBlockType.HEADER_BANNER -> {
                    val txt = resolveTokens(block.text, draft, config.useUtf8Polish, colliNumberOverride, serialSeqOverride)
                        .ifBlank { "NAGŁÓWEK" }
                    val fontH = sy(block.fontSize.heightDots)
                    val fontW = sx(block.fontSize.widthDots)
                    val padY = sy(16)
                    val boxH = fontH + padY * 2

                    when (block.bannerStyle) {
                        BannerVisualStyle.INVERTED_SOLID -> {
                            sb.appendLine("^FO$contentX,$cursorY^GB$contentW,$boxH,$boxH^FS")
                            sb.appendLine("^FO$contentX,${cursorY + padY}^FR^A0N,$fontH,$fontW^FB$contentW,1,0,${block.align.zplCode}^FD$txt^FS")
                        }
                        BannerVisualStyle.BORDERED_BOX -> {
                            sb.appendLine("^FO$contentX,$cursorY^GB$contentW,$boxH,$strokeThin^FS")
                            sb.appendLine("^FO${contentX + sx(10)},${cursorY + padY}^A0N,$fontH,$fontW^FB${contentW - sx(20)},1,0,${block.align.zplCode}^FD$txt^FS")
                        }
                        BannerVisualStyle.PLAIN_BOLD -> {
                            sb.appendLine("^FO$contentX,$cursorY^A0N,$fontH,$fontW^FB$contentW,1,0,${block.align.zplCode}^FD$txt^FS")
                        }
                    }
                    cursorY += (if (block.bannerStyle == BannerVisualStyle.PLAIN_BOLD) fontH + sy(6) else boxH) + blockGap
                }

                LabelBlockType.TEXT -> {
                    val txt = resolveTokens(block.text, draft, config.useUtf8Polish, colliNumberOverride, serialSeqOverride)
                    if (txt.isNotBlank()) {
                        val fontH = sy(block.fontSize.heightDots)
                        val fontW = sx(block.fontSize.widthDots)
                        val lines = ((txt.length * fontW * 0.55f) / contentW.toFloat()).roundToInt().coerceIn(1, 3)
                        val blockH = (fontH * lines) + ((lines - 1) * sy(6))
                        sb.appendLine("^FO$contentX,$cursorY^A0N,$fontH,$fontW^FB$contentW,$lines,${sy(6)},${block.align.zplCode}^FD$txt^FS")
                        cursorY += blockH + blockGap
                    }
                }

                LabelBlockType.DIVIDER -> {
                    if (block.isHazardStrip) {
                        val stripH = sy(40)
                        val txt = resolveTokens(block.text.ifBlank { "!!! UWAGA !!!" }, draft, config.useUtf8Polish, colliNumberOverride, serialSeqOverride)
                        sb.appendLine("^FO$contentX,$cursorY^GB$contentW,$stripH,$strokeThin^FS")
                        sb.appendLine("^FO$contentX,${cursorY + sy(8)}^A0N,${sy(24)},${sx(24)}^FB$contentW,1,0,C^FD$txt^FS")
                        cursorY += stripH + blockGap
                    } else {
                        val thick = sd(block.dividerThicknessDots.coerceIn(1, 12))
                        sb.appendLine("^FO$contentX,$cursorY^GB$contentW,$thick,$thick^FS")
                        cursorY += thick + blockGap
                    }
                }

                LabelBlockType.KEY_VALUE_ROW -> {
                    val leftTitle = resolveTokens(block.text, draft, config.useUtf8Polish, colliNumberOverride, serialSeqOverride)
                    val leftVal = resolveTokens(block.secondaryLabel, draft, config.useUtf8Polish, colliNumberOverride, serialSeqOverride)
                    val rightParts = block.secondaryValue.split("|", limit = 2)
                    val rightTitle = resolveTokens(rightParts.getOrNull(0)?.trim().orEmpty(), draft, config.useUtf8Polish, colliNumberOverride, serialSeqOverride)
                    val rightVal = resolveTokens(rightParts.getOrNull(1)?.trim().orEmpty(), draft, config.useUtf8Polish, colliNumberOverride, serialSeqOverride)
                    val hasLeft = leftTitle.isNotBlank() || leftVal.isNotBlank()
                    val hasRight = rightTitle.isNotBlank() || rightVal.isNotBlank()
                    if (hasLeft || hasRight) {
                        val cellH = sy(74)
                        if (hasLeft && hasRight) {
                            val halfW = (contentW - sx(12)) / 2
                            sb.appendLine("^FO$contentX,$cursorY^GB$halfW,$cellH,$strokeThin^FS")
                            sb.appendLine("^FO${contentX + sx(10)},${cursorY + sy(8)}^A0N,${sy(20)},${sx(20)}^FD$leftTitle^FS")
                            sb.appendLine("^FO${contentX + sx(10)},${cursorY + sy(34)}^A0N,${sy(32)},${sx(30)}^FB${halfW - sx(16)},1,0,L^FD$leftVal^FS")

                            val rightX = contentX + halfW + sx(12)
                            sb.appendLine("^FO$rightX,$cursorY^GB$halfW,$cellH,$strokeThin^FS")
                            sb.appendLine("^FO${rightX + sx(10)},${cursorY + sy(8)}^A0N,${sy(20)},${sx(20)}^FD$rightTitle^FS")
                            sb.appendLine("^FO${rightX + sx(10)},${cursorY + sy(34)}^A0N,${sy(32)},${sx(30)}^FB${halfW - sx(16)},1,0,L^FD$rightVal^FS")
                        } else {
                            val title = if (hasLeft) leftTitle else rightTitle
                            val value = if (hasLeft) leftVal else rightVal
                            sb.appendLine("^FO$contentX,$cursorY^GB$contentW,$cellH,$strokeThin^FS")
                            sb.appendLine("^FO${contentX + sx(10)},${cursorY + sy(8)}^A0N,${sy(20)},${sx(20)}^FD$title^FS")
                            sb.appendLine("^FO${contentX + sx(10)},${cursorY + sy(34)}^A0N,${sy(32)},${sx(30)}^FB${contentW - sx(20)},1,0,L^FD$value^FS")
                        }
                        cursorY += cellH + blockGap
                    }
                }

                LabelBlockType.BARCODE -> {
                    cursorY += appendCustomBarcodeBlockZpl(
                        sb = sb,
                        block = block,
                        draft = draft,
                        config = config,
                        contentX = contentX,
                        contentW = contentW,
                        startY = cursorY,
                        pw = pw,
                        margin = margin,
                        strokeThin = strokeThin,
                        sx = ::sx,
                        sy = ::sy,
                        sd = ::sd,
                        colliNumberOverride = colliNumberOverride,
                        serialSeqOverride = serialSeqOverride
                    ) + blockGap
                }
            }
        }

        sb.appendLine("^PQ$copies,0,1,Y")
        sb.append("^XZ")
        return sb.toString()
    }

    private fun appendCustomBarcodeBlockZpl(
        sb: StringBuilder,
        block: LabelBlock,
        draft: PrintLabelDraft,
        config: ZebraPrinterConfig,
        contentX: Int,
        contentW: Int,
        startY: Int,
        pw: Int,
        margin: Int,
        strokeThin: Int,
        sx: (Int) -> Int,
        sy: (Int) -> Int,
        sd: (Int) -> Int,
        colliNumberOverride: Int?,
        serialSeqOverride: Int?
    ): Int {
        var usedH = 0
        val caption = resolveTokens(block.secondaryLabel, draft, config.useUtf8Polish, colliNumberOverride, serialSeqOverride)
        if (caption.isNotBlank()) {
            val capH = sy(22)
            sb.appendLine("^FO$contentX,$startY^A0N,$capH,${sx(20)}^FB$contentW,1,0,${block.align.zplCode}^FD$caption^FS")
            usedH += capH + sy(6)
        }

        val resolvedRaw = resolveTokens(
            template = block.barcodeData.ifBlank { "{{AWB}}" },
            draft = draft,
            useUtf8Polish = config.useUtf8Polish,
            colliNumberOverride = colliNumberOverride,
            serialSeqOverride = serialSeqOverride
        )
        val payload = BarcodeEncoder.sanitizeForZpl(block.barcodeSymbology, resolvedRaw)
        val hriFlag = if (block.barcodeShowHumanText) "Y" else "N"
        val barY = startY + usedH

        if (block.barcodeSymbology.is2D) {
            val mag = sd(block.barcodeModuleWidth.coerceIn(2, 10)).coerceIn(2, 12)
            val est2DSize = when (block.barcodeSymbology) {
                BarcodeSymbology.QR_CODE -> (25 * mag)
                BarcodeSymbology.DATA_MATRIX -> (18 * mag)
                BarcodeSymbology.PDF417 -> (contentW * 0.72f).roundToInt()
                else -> 140
            }.coerceIn(sx(90), contentW)
            val x2d = when (block.align) {
                LabelTextAlign.LEFT -> contentX
                LabelTextAlign.RIGHT -> (contentX + contentW - est2DSize).coerceAtLeast(contentX)
                LabelTextAlign.CENTER -> (contentX + (contentW - est2DSize) / 2).coerceAtLeast(contentX)
            }
            when (block.barcodeSymbology) {
                BarcodeSymbology.QR_CODE -> {
                    sb.appendLine("^FO$x2d,$barY^BQN,2,$mag^FDQA,$payload^FS")
                    usedH += est2DSize + sy(8)
                }
                BarcodeSymbology.DATA_MATRIX -> {
                    sb.appendLine("^FO$x2d,$barY^BXN,$mag,200^FD$payload^FS")
                    usedH += est2DSize + sy(12)
                }
                BarcodeSymbology.PDF417 -> {
                    val rowH = sd(10).coerceIn(6, 18)
                    val cols = ((contentW / sd(3).coerceAtLeast(2)) / 18).coerceIn(4, 12)
                    sb.appendLine("^FO$contentX,$barY^BY${sd(2)},2,$rowH^B7N,$rowH,3,$cols,0,N^FD$payload^FS")
                    usedH += sy(110)
                }
                else -> Unit
            }
            if (block.barcodeShowHumanText) {
                val txtH = sy(22)
                sb.appendLine("^FO$contentX,${startY + usedH}^A0N,$txtH,${sx(20)}^FB$contentW,1,0,${block.align.zplCode}^FD$payload^FS")
                usedH += txtH + sy(6)
            }
        } else {
            val mod = sd(block.barcodeModuleWidth.coerceIn(1, 6)).coerceIn(1, 8)
            val barH = sy(block.barcodeHeightDots.coerceIn(50, 260))
            val approxModules = when (block.barcodeSymbology) {
                BarcodeSymbology.EAN_13 -> 95
                BarcodeSymbology.ITF_14 -> (payload.length * 9) + 12
                BarcodeSymbology.CODE_39 -> ((payload.length + 2) * 13)
                else -> (payload.length * 11) + 35
            }
            val estWidth = (approxModules * mod).coerceAtMost(contentW)
            val barX = when (block.align) {
                LabelTextAlign.LEFT -> contentX + sx(8)
                LabelTextAlign.RIGHT -> (contentX + contentW - estWidth - sx(8)).coerceAtLeast(contentX)
                LabelTextAlign.CENTER -> ((pw - estWidth) / 2).coerceIn(margin + sx(12), pw - margin - sx(120))
            }

            if (block.barcodeBearerFrame) {
                val framePad = sy(10)
                val frameH = barH + (if (block.barcodeShowHumanText) sy(44) else sy(20))
                sb.appendLine("^FO$contentX,$barY^GB$contentW,$frameH,$strokeThin^FS")
                usedH += framePad
            }
            val actualBarY = startY + usedH
            val bcCmd = when (block.barcodeSymbology) {
                BarcodeSymbology.CODE_128 -> "^BCN,$barH,$hriFlag,N,N"
                BarcodeSymbology.CODE_39 -> "^B3N,N,$barH,$hriFlag,N"
                BarcodeSymbology.EAN_13 -> "^BEN,$barH,$hriFlag,N"
                BarcodeSymbology.ITF_14 -> "^B2N,$barH,$hriFlag,N,N"
                else -> "^BCN,$barH,$hriFlag,N,N"
            }
            sb.appendLine("^FO$barX,$actualBarY^BY$mod,2.5,$barH$bcCmd^FD$payload^FS")
            usedH += barH + (if (block.barcodeShowHumanText) sy(34) else sy(8)) + (if (block.barcodeBearerFrame) sy(14) else 0)
        }
        return usedH
    }

    fun buildTestLabelZpl(config: ZebraPrinterConfig): String {
        val draft = PrintLabelDraft(
            awb = "1234567890",
            carrier = "DHL",
            sector = "ZM600 OK",
            colliIndex = 1,
            colliTotal = 1,
            weightKg = 12.5,
            operatorName = "TEST KALIBRACJI",
            timestamp = java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(java.util.Date()),
            note = "IP: ${config.ipAddress.ifBlank { "TEST" }}:${config.port}",
            referenceCode = "CAL-${config.darkness}SD",
            isPriority = true,
            headerText = "TEST DRUKARKI ZEBRA ZM600",
            copies = 1,
            barcodeType = LabelBarcodeType.BOTH
        )
        return buildLabelZpl(draft, config)
    }

    suspend fun testConnection(ip: String, port: Int): Result<String> {
        return ZebraSocketService.queryHostStatus(ip = ip, port = port).map { it.summaryMessage }
    }

    internal fun parseHostStatusLines(lines: List<String>): String {
        return ZebraSocketService.parseHostStatus(lines).summaryMessage
    }

    suspend fun sendRawZpl(
        ip: String,
        port: Int,
        zpl: String,
        useUtf8Polish: Boolean
    ): Result<Int> {
        return ZebraSocketService.sendZpl(
            ip = ip,
            port = port,
            zpl = zpl,
            useUtf8Polish = useUtf8Polish
        ).map { it.bytesSent }
    }
}
