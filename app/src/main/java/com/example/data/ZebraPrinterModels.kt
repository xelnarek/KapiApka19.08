package com.example.data

import com.example.service.BarcodeSymbology
import kotlinx.serialization.Serializable

@Serializable
data class ZebraPrinterProfile(
    val id: String,
    val name: String,
    val ipAddress: String,
    val port: Int = 9100
)

@Serializable
data class ZebraPrinterConfig(
    val activeProfileId: String = "zm600_default",
    val printerName: String = "Zebra ZM600 (Magazyn)",
    val ipAddress: String = "",
    val port: Int = 9100,
    val labelWidthMm: Int = 100,
    val labelHeightMm: Int = 150,
    val dpi: Int = 203,
    val darkness: Int = 18,       // ~SD0..~SD30
    val printSpeed: Int = 4,      // ^PR2..^PR6 ips
    val offsetX: Int = 0,         // kalibracja X w punktach (dots)
    val offsetY: Int = 0,         // kalibracja Y w punktach (dots)
    val invertOrientation: Boolean = false, // ^POI (180°) zamiast ^PON
    val useUtf8Polish: Boolean = true,
    val profiles: List<ZebraPrinterProfile> = listOf(
        ZebraPrinterProfile(
            id = "zm600_default",
            name = "Zebra ZM600 (Magazyn)",
            ipAddress = "",
            port = 9100
        )
    )
)

@Serializable
enum class LabelBarcodeType(val label: String) {
    CODE128("CODE 128"),
    QR("QR CODE"),
    DATA_MATRIX("DATA MATRIX"),
    BOTH("128 + QR"),
    CODE128_DATA_MATRIX("128 + DM")
}

@Serializable
enum class LabelLayoutStyle(val label: String, val subtitle: String) {
    STANDARD("STANDARD", "Zrównoważony układ kurierski"),
    EXPRESS_BOLD("WIELKI SEKTOR", "Maksymalny blok sektora z daleka"),
    PALLET_FULL("PALETA / REGAŁ", "Dodatkowe pola daty, godziny i zlecenia")
}

@Serializable
enum class LabelBorderStyle(val label: String) {
    NONE("Brak"),
    THIN("Ramka"),
    DOUBLE("Podwójna"),
    CORNERS_ONLY("Narożniki")
}

@Serializable
enum class LabelDensityPreset(val spacingDots: Int, val label: String) {
    COMPACT(8, "Kompakt"),
    STANDARD(14, "Standard"),
    RELAXED(24, "Luźny")
}

@Serializable
enum class LabelTextAlign(val zplCode: String, val label: String) {
    LEFT("L", "Lewo"),
    CENTER("C", "Środek"),
    RIGHT("R", "Prawo")
}

@Serializable
enum class LabelFontSize(val heightDots: Int, val widthDots: Int, val previewSp: Float, val label: String) {
    XS(22, 20, 8.5f, "XS"),
    S(30, 28, 10.5f, "S"),
    M(44, 40, 13.5f, "M"),
    L(72, 66, 19f, "L"),
    XL(128, 118, 28f, "XL")
}

@Serializable
enum class LabelBlockType(val label: String) {
    HEADER_BANNER("Baner / Nagłówek"),
    BARCODE("Kod kreskowy"),
    TEXT("Tekst / Opis"),
    KEY_VALUE_ROW("Para pól (2 kol.)"),
    DIVIDER("Linia / Pasek")
}

@Serializable
enum class BannerVisualStyle(val label: String) {
    INVERTED_SOLID("Czarny blok"),
    BORDERED_BOX("Ramka"),
    PLAIN_BOLD("Sam tekst")
}

@Serializable
data class LabelBlock(
    val id: String,
    val type: LabelBlockType,
    val isVisible: Boolean = true,
    val text: String = "",
    val secondaryLabel: String = "",
    val secondaryValue: String = "",
    val align: LabelTextAlign = LabelTextAlign.CENTER,
    val fontSize: LabelFontSize = LabelFontSize.M,
    val bannerStyle: BannerVisualStyle = BannerVisualStyle.INVERTED_SOLID,
    val barcodeSymbology: BarcodeSymbology = BarcodeSymbology.CODE_128,
    val barcodeData: String = "{{AWB}}",
    val barcodeHeightDots: Int = 140,
    val barcodeModuleWidth: Int = 3,
    val barcodeShowHumanText: Boolean = true,
    val barcodeBearerFrame: Boolean = false,
    val dividerThicknessDots: Int = 3,
    val isHazardStrip: Boolean = false
)

@Serializable
data class CustomLabelDesign(
    val borderStyle: LabelBorderStyle = LabelBorderStyle.THIN,
    val marginDots: Int = 24,
    val density: LabelDensityPreset = LabelDensityPreset.STANDARD,
    val showGridInPreview: Boolean = false,
    val blocks: List<LabelBlock> = emptyList()
)

@Serializable
data class LabelTemplateConfig(
    val id: String,
    val name: String,
    val isBuiltIn: Boolean = false,
    val layoutStyle: LabelLayoutStyle = LabelLayoutStyle.STANDARD,
    val headerText: String = "KAPIKLUSKA WMS",
    val showCarrierBadge: Boolean = true,
    val showSectorBanner: Boolean = true,
    val barcodeType: LabelBarcodeType = LabelBarcodeType.BOTH,
    val showColliBox: Boolean = true,
    val showWeightBox: Boolean = true,
    val showTimestamp: Boolean = true,
    val defaultNote: String = "",
    val defaultLocationSlot: String = "",
    val defaultPriority: Boolean = false,
    val defaultFragile: Boolean = false,
    val sectorBannerScale: Float = 1.0f,
    val customRawZplOverride: String = "",
    val isCustomBlockMode: Boolean = false,
    val customDesign: CustomLabelDesign? = null
)

data class PrintLabelDraft(
    val awb: String = "",
    val carrier: String = "KURIER",
    val sector: String = "PATON",
    val colliIndex: Int = 1,
    val colliTotal: Int = 1,
    val weightKg: Double? = null,
    val operatorName: String = "Operator",
    val timestamp: String = "",
    val note: String = "",
    val locationSlot: String = "",
    val referenceCode: String = "",
    val isPriority: Boolean = false,
    val isFragile: Boolean = false,
    val headerText: String = "KAPIKLUSKA WMS",
    val copies: Int = 1,
    val printAllMultiColliSeries: Boolean = false,
    val templateId: String = "standard_100x150",
    val layoutStyle: LabelLayoutStyle = LabelLayoutStyle.STANDARD,
    val barcodeType: LabelBarcodeType = LabelBarcodeType.BOTH,
    val showCarrierBadge: Boolean = true,
    val showSectorBanner: Boolean = true,
    val showColliBox: Boolean = true,
    val showWeightBox: Boolean = true,
    val showTimestamp: Boolean = true,
    val useCustomRawZpl: Boolean = false,
    val rawZplOverride: String = "",
    val isCustomBlockMode: Boolean = false,
    val customDesign: CustomLabelDesign = ZebraDefaultTemplates.defaultCustomDesign(),
    val serialEnabled: Boolean = false,
    val serialStart: Int = 1,
    val serialStep: Int = 1,
    val serialCount: Int = 1,
    val serialPadDigits: Int = 4
)

enum class PrinterStatusKind {
    IDLE,
    CHECKING,
    ONLINE,
    PRINTING,
    ERROR
}

data class PrinterConnectionState(
    val status: PrinterStatusKind = PrinterStatusKind.IDLE,
    val message: String = "Brak skonfigurowanego IP",
    val details: String = "Wpisz adres IP drukarki Zebra ZM600 (port 9100)",
    val lastCheckedAt: String = ""
)

object ZebraDefaultTemplates {

    fun defaultCustomDesign(): CustomLabelDesign = CustomLabelDesign(
        borderStyle = LabelBorderStyle.THIN,
        marginDots = 24,
        density = LabelDensityPreset.STANDARD,
        blocks = listOf(
            LabelBlock(
                id = "blk_hdr",
                type = LabelBlockType.HEADER_BANNER,
                text = "{{HEADER}}",
                align = LabelTextAlign.LEFT,
                fontSize = LabelFontSize.S,
                bannerStyle = BannerVisualStyle.PLAIN_BOLD
            ),
            LabelBlock(
                id = "blk_sec",
                type = LabelBlockType.HEADER_BANNER,
                text = "{{SECTOR}}",
                align = LabelTextAlign.CENTER,
                fontSize = LabelFontSize.XL,
                bannerStyle = BannerVisualStyle.INVERTED_SOLID
            ),
            LabelBlock(
                id = "blk_bc1",
                type = LabelBlockType.BARCODE,
                secondaryLabel = "KOD PRZESYŁKI / INDEKS",
                barcodeSymbology = BarcodeSymbology.CODE_128,
                barcodeData = "{{AWB}}",
                barcodeHeightDots = 156,
                barcodeModuleWidth = 3,
                barcodeShowHumanText = true
            ),
            LabelBlock(
                id = "blk_kv",
                type = LabelBlockType.KEY_VALUE_ROW,
                text = "SZTUKI (COLLI)",
                secondaryLabel = "{{COLLI}}",
                secondaryValue = "WAGA | {{WEIGHT}}"
            ),
            LabelBlock(
                id = "blk_bc2",
                type = LabelBlockType.BARCODE,
                secondaryLabel = "KOD SZYBKIEGO SKANU 2D",
                barcodeSymbology = BarcodeSymbology.QR_CODE,
                barcodeData = "{{AWB}}",
                barcodeHeightDots = 120,
                barcodeModuleWidth = 5,
                align = LabelTextAlign.CENTER,
                barcodeShowHumanText = false
            ),
            LabelBlock(
                id = "blk_dt",
                type = LabelBlockType.TEXT,
                text = "DATA: {{TIME}} • OP: {{OPERATOR}}",
                align = LabelTextAlign.LEFT,
                fontSize = LabelFontSize.XS
            )
        )
    )

    fun buildCustomFromClassicDraft(draft: PrintLabelDraft): CustomLabelDesign {
        val blocks = mutableListOf<LabelBlock>()
        blocks.add(
            LabelBlock(
                id = "conv_hdr",
                type = LabelBlockType.HEADER_BANNER,
                text = draft.headerText.ifBlank { "KAPIKLUSKA WMS" },
                align = LabelTextAlign.LEFT,
                fontSize = LabelFontSize.S,
                bannerStyle = BannerVisualStyle.PLAIN_BOLD
            )
        )
        if (draft.isPriority || draft.isFragile) {
            blocks.add(
                LabelBlock(
                    id = "conv_haz",
                    type = LabelBlockType.DIVIDER,
                    text = listOfNotNull(
                        if (draft.isPriority) "!!! PRIORYTET !!!" else null,
                        if (draft.isFragile) "OSTROŻNIE - SZKŁO" else null
                    ).joinToString(" • "),
                    isHazardStrip = true
                )
            )
        }
        if (draft.showSectorBanner) {
            blocks.add(
                LabelBlock(
                    id = "conv_sec",
                    type = LabelBlockType.HEADER_BANNER,
                    text = "{{SECTOR}}",
                    align = LabelTextAlign.CENTER,
                    fontSize = if (draft.layoutStyle == LabelLayoutStyle.EXPRESS_BOLD) LabelFontSize.XL else LabelFontSize.L,
                    bannerStyle = BannerVisualStyle.INVERTED_SOLID
                )
            )
        }
        if (draft.barcodeType == LabelBarcodeType.CODE128 ||
            draft.barcodeType == LabelBarcodeType.BOTH ||
            draft.barcodeType == LabelBarcodeType.CODE128_DATA_MATRIX
        ) {
            blocks.add(
                LabelBlock(
                    id = "conv_bc1",
                    type = LabelBlockType.BARCODE,
                    secondaryLabel = "NUMER AWB",
                    barcodeSymbology = BarcodeSymbology.CODE_128,
                    barcodeData = draft.awb.ifBlank { "{{AWB}}" },
                    barcodeHeightDots = 156,
                    barcodeModuleWidth = 3,
                    barcodeShowHumanText = true
                )
            )
        }
        if (draft.showColliBox || draft.showWeightBox) {
            blocks.add(
                LabelBlock(
                    id = "conv_kv1",
                    type = LabelBlockType.KEY_VALUE_ROW,
                    text = if (draft.showColliBox) "SZTUKI (COLLI)" else "",
                    secondaryLabel = if (draft.showColliBox) "{{COLLI}}" else "",
                    secondaryValue = if (draft.showWeightBox) "WAGA BRUTTO | {{WEIGHT}}" else ""
                )
            )
        }
        if (draft.showTimestamp || draft.referenceCode.isNotBlank()) {
            blocks.add(
                LabelBlock(
                    id = "conv_kv2",
                    type = LabelBlockType.KEY_VALUE_ROW,
                    text = if (draft.showTimestamp) "DATA I GODZINA" else "",
                    secondaryLabel = if (draft.showTimestamp) "{{TIME}}" else "",
                    secondaryValue = if (draft.referenceCode.isNotBlank()) "ZLECENIE | ${draft.referenceCode}" else ""
                )
            )
        }
        if (draft.barcodeType == LabelBarcodeType.QR || draft.barcodeType == LabelBarcodeType.BOTH) {
            blocks.add(
                LabelBlock(
                    id = "conv_qr",
                    type = LabelBlockType.BARCODE,
                    secondaryLabel = "KOD QR PRZESYŁKI",
                    barcodeSymbology = BarcodeSymbology.QR_CODE,
                    barcodeData = draft.awb.ifBlank { "{{AWB}}" },
                    barcodeModuleWidth = 5,
                    barcodeShowHumanText = false
                )
            )
        }
        if (draft.barcodeType == LabelBarcodeType.DATA_MATRIX || draft.barcodeType == LabelBarcodeType.CODE128_DATA_MATRIX) {
            blocks.add(
                LabelBlock(
                    id = "conv_dm",
                    type = LabelBlockType.BARCODE,
                    secondaryLabel = "DATA MATRIX PRZESYŁKI",
                    barcodeSymbology = BarcodeSymbology.DATA_MATRIX,
                    barcodeData = draft.awb.ifBlank { "{{AWB}}" },
                    barcodeModuleWidth = 6,
                    barcodeShowHumanText = false
                )
            )
        }
        if (draft.note.isNotBlank()) {
            blocks.add(
                LabelBlock(
                    id = "conv_note",
                    type = LabelBlockType.TEXT,
                    text = "UWAGI: ${draft.note}",
                    align = LabelTextAlign.LEFT,
                    fontSize = LabelFontSize.S
                )
            )
        }
        if (draft.showTimestamp) {
            blocks.add(
                LabelBlock(
                    id = "conv_meta",
                    type = LabelBlockType.TEXT,
                    text = "OP: {{OPERATOR}} • {{TIME}}",
                    align = LabelTextAlign.LEFT,
                    fontSize = LabelFontSize.XS
                )
            )
        }
        return CustomLabelDesign(
            borderStyle = LabelBorderStyle.THIN,
            marginDots = 24,
            density = LabelDensityPreset.STANDARD,
            blocks = blocks
        )
    }

    val builtInTemplates: List<LabelTemplateConfig> = listOf(
        LabelTemplateConfig(
            id = "standard_100x150",
            name = "Sektorowa Standard 100×150",
            isBuiltIn = true,
            layoutStyle = LabelLayoutStyle.STANDARD,
            headerText = "KAPIKLUSKA WMS • SEKTOR",
            showCarrierBadge = true,
            showSectorBanner = true,
            barcodeType = LabelBarcodeType.BOTH,
            showColliBox = true,
            showWeightBox = true,
            showTimestamp = true,
            defaultNote = ""
        ),
        LabelTemplateConfig(
            id = "express_bold_100x150",
            name = "Wielki Sektor (Hala)",
            isBuiltIn = true,
            layoutStyle = LabelLayoutStyle.EXPRESS_BOLD,
            headerText = "WYDANIE EXPRESS • SEKTOR",
            showCarrierBadge = true,
            showSectorBanner = true,
            barcodeType = LabelBarcodeType.BOTH,
            showColliBox = true,
            showWeightBox = false,
            showTimestamp = true,
            defaultNote = "PRIORYTET ZAŁADUNKU",
            defaultPriority = true
        ),
        LabelTemplateConfig(
            id = "multi_colli_100x150",
            name = "Wielopaczka 1/N (Paleta)",
            isBuiltIn = true,
            layoutStyle = LabelLayoutStyle.PALLET_FULL,
            headerText = "WIELOPACZKA • KONTROLA SZTUK",
            showCarrierBadge = true,
            showSectorBanner = true,
            barcodeType = LabelBarcodeType.BOTH,
            showColliBox = true,
            showWeightBox = true,
            showTimestamp = true,
            defaultNote = "SPRAWDŹ KOMPLETNOŚĆ SZTUK"
        ),
        LabelTemplateConfig(
            id = "zostaje_buffer_100x150",
            name = "Zjazd na stan ZOSTAJE",
            isBuiltIn = true,
            layoutStyle = LabelLayoutStyle.STANDARD,
            headerText = "BUFOR PRZYJĘĆ • ZOSTAJE",
            showCarrierBadge = true,
            showSectorBanner = true,
            barcodeType = LabelBarcodeType.CODE128,
            showColliBox = true,
            showWeightBox = true,
            showTimestamp = true,
            defaultNote = "ODŁÓŻ DO STREFY BUFOROWEJ"
        ),
        LabelTemplateConfig(
            id = "custom_barcode_studio",
            name = "Kreator Kodów (Własny 1D/2D)",
            isBuiltIn = true,
            isCustomBlockMode = true,
            customDesign = defaultCustomDesign()
        ),
        LabelTemplateConfig(
            id = "custom_ean13_product",
            name = "Towarowa EAN-13 + SKU",
            isBuiltIn = true,
            isCustomBlockMode = true,
            customDesign = CustomLabelDesign(
                borderStyle = LabelBorderStyle.DOUBLE,
                marginDots = 22,
                density = LabelDensityPreset.STANDARD,
                blocks = listOf(
                    LabelBlock(
                        id = "ean_hdr",
                        type = LabelBlockType.HEADER_BANNER,
                        text = "ETYKIETA TOWAROWA • KAPIKLUSKA",
                        align = LabelTextAlign.CENTER,
                        fontSize = LabelFontSize.S,
                        bannerStyle = BannerVisualStyle.INVERTED_SOLID
                    ),
                    LabelBlock(
                        id = "ean_name",
                        type = LabelBlockType.TEXT,
                        text = "KOMPONENT MAGAZYNOWY PREMIUM",
                        align = LabelTextAlign.CENTER,
                        fontSize = LabelFontSize.M
                    ),
                    LabelBlock(
                        id = "ean_bc",
                        type = LabelBlockType.BARCODE,
                        secondaryLabel = "KOD PRODUKTU EAN-13",
                        barcodeSymbology = BarcodeSymbology.EAN_13,
                        barcodeData = "5901234567893",
                        barcodeHeightDots = 150,
                        barcodeModuleWidth = 4,
                        barcodeShowHumanText = true
                    ),
                    LabelBlock(
                        id = "ean_kv",
                        type = LabelBlockType.KEY_VALUE_ROW,
                        text = "INDEKS SKU",
                        secondaryLabel = "SKU-{{SEQ}}",
                        secondaryValue = "PARTIA | LOT-2026"
                    ),
                    LabelBlock(
                        id = "ean_qr",
                        type = LabelBlockType.BARCODE,
                        secondaryLabel = "KARTA PRODUKTU (QR)",
                        barcodeSymbology = BarcodeSymbology.QR_CODE,
                        barcodeData = "SKU-{{SEQ}}|EAN:5901234567893",
                        barcodeModuleWidth = 5,
                        barcodeShowHumanText = false
                    )
                )
            )
        ),
        LabelTemplateConfig(
            id = "custom_shelf_code39",
            name = "Lokalizacja Regału (Code 39)",
            isBuiltIn = true,
            isCustomBlockMode = true,
            customDesign = CustomLabelDesign(
                borderStyle = LabelBorderStyle.THIN,
                marginDots = 20,
                density = LabelDensityPreset.COMPACT,
                blocks = listOf(
                    LabelBlock(
                        id = "sh_hdr",
                        type = LabelBlockType.HEADER_BANNER,
                        text = "STREFA SKŁADOWANIA • REGAŁ",
                        align = LabelTextAlign.CENTER,
                        fontSize = LabelFontSize.S,
                        bannerStyle = BannerVisualStyle.BORDERED_BOX
                    ),
                    LabelBlock(
                        id = "sh_loc",
                        type = LabelBlockType.HEADER_BANNER,
                        text = "A1-P02-K04",
                        align = LabelTextAlign.CENTER,
                        fontSize = LabelFontSize.XL,
                        bannerStyle = BannerVisualStyle.INVERTED_SOLID
                    ),
                    LabelBlock(
                        id = "sh_bc",
                        type = LabelBlockType.BARCODE,
                        secondaryLabel = "KOD LOKALIZACJI (CODE 39)",
                        barcodeSymbology = BarcodeSymbology.CODE_39,
                        barcodeData = "A1-P02-K04",
                        barcodeHeightDots = 170,
                        barcodeModuleWidth = 3,
                        barcodeShowHumanText = true
                    ),
                    LabelBlock(
                        id = "sh_div",
                        type = LabelBlockType.DIVIDER,
                        dividerThicknessDots = 4
                    ),
                    LabelBlock(
                        id = "sh_note",
                        type = LabelBlockType.TEXT,
                        text = "POZIOM 2 • MAX OBCIĄŻENIE 800 KG",
                        align = LabelTextAlign.CENTER,
                        fontSize = LabelFontSize.S
                    )
                )
            )
        ),
        LabelTemplateConfig(
            id = "custom_dual_2d",
            name = "Przemysłowa 128 + DataMatrix",
            isBuiltIn = true,
            isCustomBlockMode = true,
            customDesign = CustomLabelDesign(
                borderStyle = LabelBorderStyle.CORNERS_ONLY,
                marginDots = 24,
                density = LabelDensityPreset.STANDARD,
                blocks = listOf(
                    LabelBlock(
                        id = "dm_hdr",
                        type = LabelBlockType.HEADER_BANNER,
                        text = "IDENTYFIKATOR SERYJNY #{{SEQ}}",
                        align = LabelTextAlign.CENTER,
                        fontSize = LabelFontSize.M,
                        bannerStyle = BannerVisualStyle.INVERTED_SOLID
                    ),
                    LabelBlock(
                        id = "dm_128",
                        type = LabelBlockType.BARCODE,
                        secondaryLabel = "GS1 / CODE 128",
                        barcodeSymbology = BarcodeSymbology.CODE_128,
                        barcodeData = "SN-2026-{{SEQ}}",
                        barcodeHeightDots = 140,
                        barcodeModuleWidth = 3,
                        barcodeShowHumanText = true
                    ),
                    LabelBlock(
                        id = "dm_2d",
                        type = LabelBlockType.BARCODE,
                        secondaryLabel = "DATA MATRIX (2D)",
                        barcodeSymbology = BarcodeSymbology.DATA_MATRIX,
                        barcodeData = "SN:2026-{{SEQ}};SEC:{{SECTOR}};AWB:{{AWB}}",
                        barcodeModuleWidth = 6,
                        barcodeShowHumanText = false
                    ),
                    LabelBlock(
                        id = "dm_kv",
                        type = LabelBlockType.KEY_VALUE_ROW,
                        text = "SEKTOR",
                        secondaryLabel = "{{SECTOR}}",
                        secondaryValue = "DATA | {{TIME}}"
                    )
                )
            )
        )
    )
}
