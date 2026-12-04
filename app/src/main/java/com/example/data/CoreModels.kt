package com.example.data

import android.content.Context
import androidx.annotation.Keep
import com.example.service.BarcodeSymbology
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@Keep
data class PackageModel(
    val id: String = "",
    val awb: String = "",
    val colli: Int? = null,
    val weight: Double? = null,
    val scanned: Int = 0,
    val status: String = "ZOSTAJE",
    val dest: String = "BRAK",
    val dateIn: String = "",
    val dateOut: String? = null,
    val source: String = "MANUAL",
    val sector: String = dest,
    val note: String = "",
    val isPriority: Boolean = false,
    val isFragile: Boolean = false,
    val carrier: String = "GENERAL",
    val historyTime: String? = null,
    val colliSource: String = "NONE",
    val weightSource: String = "NONE"
) {
    val isDhl: Boolean get() = AwbValidator.isDhl(awb)
    val isFedEx: Boolean get() = AwbValidator.isFedEx(awb)
}

@Keep
data class WarehouseLogEntry(
    val id: String = UUID.randomUUID().toString(),
    val timestamp: String = "",
    val type: String = "INFO",
    val message: String = "",
    val details: String = "",
    val user: String = "",
    val action: String = message,
    val userEmail: String = user
)

@Keep
data class StagedItem(
    val id: String = "",
    val type: String = "inbound",
    val awb: String = "",
    val colli: Int? = null,
    val weight: Double? = null,
    val dest: String = "",
    val sourceKind: String = "",
    val flowStatus: String = "",
    val status: String = "ok",
    val carrier: String = "",
    val issues: List<String> = emptyList(),
    val name: String = "",
    val quantity: Int = 1
)

@Keep
data class AtypicalRecord(
    val id: String = "",
    val title: String = "",
    val description: String = "",
    val status: String = "W MAGAZYNIE",
    val timestamp: Long = System.currentTimeMillis(),
    val documentGroupId: String = "",
    val documentNumber: String = "",
    val documentType: String = "T1",
    val carrierSide: String = "DHL",
    val packageIndex: Int = 1,
    val packageTotal: Int = 1,
    val notes: String = "",
    val photoUri: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val createdBy: String = ""
)

@Keep
data class AtypicalPendingOperation(
    val id: String = UUID.randomUUID().toString(),
    val operationType: String = "UPSERT",
    val payloadJson: String = "",
    val recordId: String = id,
    val kind: String = operationType,
    val record: AtypicalRecord? = null,
    val operationId: String = id
)

@Keep
data class AtypicalRemoteSnapshot(
    val records: List<AtypicalRecord> = emptyList(),
    val isFromCache: Boolean = false,
    val isConnected: Boolean = true,
    val errorMessage: String? = null
)

data class PackageSyncAcknowledgement(
    val uploadedIds: Set<String> = emptySet(),
    val deletedIds: Set<String> = emptySet()
)

data class AwbValidationResult(
    val isValid: Boolean = true,
    val valid: Boolean = isValid,
    val carrier: String? = null,
    val cleanedAwb: String = "",
    val message: String = ""
)

data class TrackingCandidate(
    val carrier: String = "UNKNOWN",
    val trackingNumber: String = "",
    val confidence: Double = 0.9,
    val score: Int = 85,
    val source: String = "OCR",
    val isValid: Boolean = true
)

data class ParsedPackageEntry(
    val awb: String = "",
    val dest: String = "BRAK",
    val status: String = "OCZEKIWANIE",
    val colli: Int? = null,
    val weight: Double? = null,
    val carrier: String = "",
    val flowStatus: String = status,
    val issues: List<String> = emptyList(),
    val isValid: Boolean = true
)

object AwbValidator {
    fun isValid(awb: String): Boolean = awb.isNotBlank()

    fun cleanAwb(awb: String?): String {
        if (awb.isNullOrBlank()) return ""
        return awb.trim().replace("\\s+".toRegex(), "").uppercase()
    }

    fun clean(awb: String?): String = cleanAwb(awb)

    fun cleanDhlOnly(awb: String?): String = cleanAwb(awb)

    fun isDhl(awb: String?): Boolean {
        val c = cleanAwb(awb)
        return c.startsWith("DHL") || (c.length == 10 && c.all { it.isDigit() })
    }

    fun isFedEx(awb: String?): Boolean {
        val c = cleanAwb(awb)
        return c.startsWith("FX") || ((c.length == 12 || c.length == 15 || c.length == 20 || c.length == 22) && c.all { it.isDigit() })
    }

    fun normalizeSectorName(sector: String?): String {
        val s = sector?.trim()?.uppercase().orEmpty()
        return when {
            s.isBlank() -> "BRAK"
            s in setOf("PATON", "B25", "B10", "WC", "ZOSTAJE", "A1", "A2", "B1") -> s
            else -> s
        }
    }

    fun normalizePackageStatus(status: String?): String {
        val s = status?.trim()?.uppercase().orEmpty()
        return when (s) {
            "DOSTARCZONA" -> "OCZEKIWANIE"
            "WYDANE", "WYDANA" -> "WYDANE"
            "ZOSTAJE" -> "ZOSTAJE"
            "OCZEKIWANIE" -> "OCZEKIWANIE"
            "WYMAGA POTWIERDZENIA" -> "WYMAGA POTWIERDZENIA"
            else -> if (s.isBlank()) "ZOSTAJE" else s
        }
    }

    fun sanitizePackageForIngestion(pkg: PackageModel?): PackageModel? {
        if (pkg == null) return null
        val cleanId = cleanAwb(pkg.id).ifEmpty { cleanAwb(pkg.awb) }
        if (cleanId.isEmpty()) return null
        return pkg.copy(
            id = cleanId,
            awb = cleanAwb(pkg.awb).ifEmpty { cleanId },
            dest = normalizeSectorName(pkg.dest),
            status = normalizePackageStatus(pkg.status)
        )
    }

    fun validateAwbCarrier(rawAwb: String?): AwbValidationResult {
        val clean = cleanAwb(rawAwb)
        if (clean.isBlank()) return AwbValidationResult(isValid = false, message = "Pusty kod AWB")
        val dhl = isDhl(clean)
        val fedex = isFedEx(clean)
        val carrier = when {
            dhl -> "DHL"
            fedex -> "FEDEX"
            else -> "GENERAL"
        }
        val valid = dhl || fedex || clean.length >= 8
        return AwbValidationResult(
            isValid = valid,
            valid = valid,
            carrier = carrier,
            cleanedAwb = clean,
            message = if (valid) "OK" else "Nieznany format AWB"
        )
    }

    fun validateTrackingCandidate(candidate: TrackingCandidate): Boolean {
        return candidate.isValid && candidate.trackingNumber.isNotBlank()
    }

    fun validateTrackingCandidate(s: String): Boolean = s.isNotBlank()

    fun extractPackageEntriesFromText(text: String, defaultStatus: String = "OCZEKIWANIE"): List<ParsedPackageEntry> {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val result = mutableListOf<ParsedPackageEntry>()
        for (line in lines) {
            val parsed = parseSingleStructuredLine(line)
            if (parsed != null) {
                result.add(parsed.copy(status = defaultStatus, flowStatus = defaultStatus))
            } else {
                val tokens = line.split("[\\s,;|\t]+".toRegex()).map { it.trim() }.filter { it.length >= 6 }
                for (token in tokens) {
                    val clean = cleanAwb(token)
                    if (clean.length >= 8) {
                        result.add(ParsedPackageEntry(awb = clean, status = defaultStatus, flowStatus = defaultStatus))
                    }
                }
            }
        }
        return result
    }

    fun parseSingleStructuredLine(line: String): ParsedPackageEntry? {
        val parts = line.split(";", ",", "\t", "|").map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) return null
        val clean = cleanAwb(parts[0])
        if (clean.length < 6) return null
        val colli = parts.getOrNull(1)?.toIntOrNull()
        val weight = parts.getOrNull(2)?.toDoubleOrNull()
        val dest = parts.getOrNull(3)?.let { normalizeSectorName(it) } ?: "BRAK"
        return ParsedPackageEntry(awb = clean, colli = colli, weight = weight, dest = dest)
    }

    fun mergeWithPendingQueue(list: List<PackageModel>): List<PackageModel> = list
}

fun cleanAwb(awb: String?): String = AwbValidator.cleanAwb(awb)
fun cleanDhlOnly(awb: String?): String = AwbValidator.cleanDhlOnly(awb)
fun normalizeSectorName(sector: String?): String = AwbValidator.normalizeSectorName(sector)
fun normalizePackageStatus(status: String?): String = AwbValidator.normalizePackageStatus(status)
fun sanitizePackageForIngestion(pkg: PackageModel?): PackageModel? = AwbValidator.sanitizePackageForIngestion(pkg)
fun validateAwbCarrier(rawAwb: String?): AwbValidationResult = AwbValidator.validateAwbCarrier(rawAwb)
fun validateTrackingCandidate(s: String): Boolean = AwbValidator.validateTrackingCandidate(s)
fun extractPackageEntriesFromText(text: String, defaultStatus: String = "OCZEKIWANIE"): List<ParsedPackageEntry> =
    AwbValidator.extractPackageEntriesFromText(text, defaultStatus)
fun parseSingleStructuredLine(line: String): ParsedPackageEntry? = AwbValidator.parseSingleStructuredLine(line)
fun mergeWithPendingQueue(list: List<PackageModel>): List<PackageModel> = list

fun historyTime(ts: Long): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
    return sdf.format(Date(ts))
}

class PackageOfflineSnapshotMerger

class FirestoreDatabaseProvider {
    companion object {
        fun getDatabase(context: Context? = null): FirebaseFirestore {
            return FirebaseFirestore.getInstance()
        }
        fun getActiveDatabaseName(context: Context? = null): String = "prod_kapikluska_db"
    }
}
fun getActiveDatabaseName(context: Context? = null): String = FirestoreDatabaseProvider.getActiveDatabaseName(context)

data class ZebraPrinterProfile(
    val id: String = "default",
    val name: String = "Default",
    val ipAddress: String = "192.168.1.100",
    val port: Int = 9100,
    val isBuiltIn: Boolean = false
)

data class ZebraPrinterConfig(
    val printerName: String = "Zebra ZD420",
    val ipAddress: String = "192.168.1.100",
    val port: Int = 9100,
    val activeProfileId: String = "default",
    val profiles: List<ZebraPrinterProfile> = listOf(ZebraPrinterProfile()),
    val labelWidthMm: Int = 100,
    val labelHeightMm: Int = 150,
    val dpi: Int = 203,
    val useUtf8Polish: Boolean = true,
    val printDarkness: Int = 25,
    val printSpeed: Int = 4
)

enum class BannerVisualStyle { PLAIN_BOLD, INVERTED_SOLID, BORDERED }
enum class LabelBlockType { HEADER_BANNER, KEY_VALUE_ROW, BARCODE, TEXT }
enum class LabelTextAlign { LEFT, CENTER, RIGHT }
enum class LabelFontSize { XS, S, M, L, XL }
enum class LabelBorderStyle { NONE, THIN, THICK, DOUBLE }
enum class LabelDensityPreset { COMPACT, STANDARD, RELAXED }

data class LabelBlock(
    val id: String = "",
    val type: LabelBlockType = LabelBlockType.TEXT,
    val text: String = "",
    val align: LabelTextAlign = LabelTextAlign.LEFT,
    val fontSize: LabelFontSize = LabelFontSize.M,
    val bannerStyle: BannerVisualStyle = BannerVisualStyle.PLAIN_BOLD,
    val secondaryLabel: String = "",
    val secondaryValue: String = "",
    val barcodeSymbology: BarcodeSymbology = BarcodeSymbology.CODE_128,
    val barcodeData: String = "",
    val barcodeModuleWidth: Int = 2,
    val barcodeShowHumanText: Boolean = true
)

data class CustomLabelDesign(
    val borderStyle: LabelBorderStyle = LabelBorderStyle.THIN,
    val marginDots: Int = 22,
    val density: LabelDensityPreset = LabelDensityPreset.COMPACT,
    val blocks: List<LabelBlock> = emptyList()
)

data class LabelTemplateConfig(
    val id: String = "default",
    val name: String = "Domyślna",
    val isBuiltIn: Boolean = true,
    val layoutStyle: String = "STANDARD",
    val headerText: String = "",
    val showCarrierBadge: Boolean = true,
    val showSectorBanner: Boolean = true,
    val barcodeType: String = "CODE128",
    val showColliBox: Boolean = true,
    val showWeightBox: Boolean = true,
    val showTimestamp: Boolean = true,
    val defaultNote: String = "",
    val defaultLocationSlot: String = "",
    val defaultPriority: Boolean = false,
    val defaultFragile: Boolean = false,
    val customRawZplOverride: String = "",
    val isCustomBlockMode: Boolean = false,
    val customDesign: CustomLabelDesign? = null
)

class ZebraDefaultTemplates {
    companion object {
        fun defaultCustomDesign(): CustomLabelDesign = CustomLabelDesign()
        val builtInTemplates: List<LabelTemplateConfig> = listOf(
            LabelTemplateConfig(id = "default", name = "Standardowa"),
            LabelTemplateConfig(id = "zostaje_buffer_100x150", name = "Zostaje Bufor"),
            LabelTemplateConfig(id = "multi_colli_100x150", name = "Wielopak Multi-Colli")
        )
    }
}

data class PrintLabelDraft(
    val awb: String = "",
    val carrier: String = "DHL",
    val sector: String = "A1",
    val colliIndex: Int = 1,
    val colliTotal: Int = 1,
    val weightKg: Double? = null,
    val operatorName: String = "Admin",
    val timestamp: String = "",
    val note: String = "",
    val locationSlot: String = "",
    val isPriority: Boolean = false,
    val isFragile: Boolean = false,
    val headerText: String = "",
    val copies: Int = 1,
    val printAllMultiColliSeries: Boolean = false,
    val templateId: String = "default",
    val layoutStyle: String = "STANDARD",
    val barcodeType: String = "CODE128",
    val showCarrierBadge: Boolean = true,
    val showSectorBanner: Boolean = true,
    val showColliBox: Boolean = true,
    val showWeightBox: Boolean = true,
    val showTimestamp: Boolean = true,
    val useCustomRawZpl: Boolean = false,
    val rawZplOverride: String = "",
    val isCustomBlockMode: Boolean = false,
    val customDesign: CustomLabelDesign? = null,
    val referenceCode: String = ""
)

enum class PrinterStatusKind { IDLE, CHECKING, ONLINE, ERROR, PRINTING }

data class PrinterConnectionState(
    val status: PrinterStatusKind = PrinterStatusKind.IDLE,
    val message: String = "",
    val details: String = "",
    val lastCheckedAt: String = ""
)
