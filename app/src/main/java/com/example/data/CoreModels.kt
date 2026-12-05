package com.example.data

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.example.service.BarcodeSymbology
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.serialization.Serializable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@Keep
@Serializable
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
@Serializable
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
@Serializable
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

data class OcrParsingDebugReport(
    val sourceEngine: String = "MLKIT",
    val rawTextPreview: String = "",
    val candidateCount: Int = 0,
    val acceptedCount: Int = 0,
    val reviewCount: Int = 0,
    val notes: String = "",
    val timestamp: Long = System.currentTimeMillis()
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
            else -> if (s.isBlank()) "OCZEKIWANIE" else s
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
        val valid = dhl || fedex || clean.length >= 10
        return AwbValidationResult(
            isValid = valid,
            valid = valid,
            carrier = carrier,
            cleanedAwb = clean,
            message = if (valid) "OK" else "Nieznany format AWB"
        )
    }

    fun validateTrackingCandidate(candidate: TrackingCandidate): Boolean {
        return candidate.isValid && candidate.trackingNumber.isNotBlank() && validateAwbCarrier(candidate.trackingNumber).valid
    }

    fun validateTrackingCandidate(s: String): Boolean = s.isNotBlank()

    fun extractPackageEntriesFromText(text: String, defaultStatus: String = "OCZEKIWANIE"): List<ParsedPackageEntry> {
        val normDefault = normalizePackageStatus(defaultStatus)
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val result = mutableListOf<ParsedPackageEntry>()
        for (line in lines) {
            val parsed = parseSingleStructuredLine(line)
            if (parsed != null) {
                result.add(parsed.copy(status = normDefault, flowStatus = normDefault))
            } else {
                val tokens = line.split("[\\s,;|\t]+".toRegex()).map { it.trim() }.filter { it.length >= 6 }
                for (token in tokens) {
                    val clean = cleanAwb(token)
                    if (clean.length >= 8) {
                        result.add(ParsedPackageEntry(awb = clean, status = normDefault, flowStatus = normDefault))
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

data class PendingPackageOverlay(
    val clearAllPending: Boolean = false,
    val upserts: Map<String, PackageModel> = emptyMap(),
    val deletes: Set<String> = emptySet()
)

data class MergedPackageSnapshot(
    val inbound: List<PackageModel> = emptyList(),
    val history: List<PackageModel> = emptyList(),
    val acknowledged: List<PackageModel> = emptyList()
)

object PackageOfflineSnapshotMerger {
    fun mergeWithPendingQueue(
        localInbound: List<PackageModel>,
        localHistory: List<PackageModel>,
        acknowledged: List<PackageModel>,
        remote: List<PackageModel>,
        pendingOverlay: PendingPackageOverlay
    ): MergedPackageSnapshot {
        val ackedById = acknowledged.associateBy { it.id }
        val baseRemote = if (pendingOverlay.clearAllPending) {
            emptyMap()
        } else {
            remote.associateBy { it.id }
        }
        val mergedById = baseRemote.toMutableMap()

        // Preserve unsynced local-only changes computed against last server baseline
        if (!pendingOverlay.clearAllPending) {
            val currentLocal = (localInbound + localHistory).associateBy { it.id }
            currentLocal.forEach { (id, localPkg) ->
                val baselinePkg = ackedById[id]
                if (baselinePkg != null && baselinePkg != localPkg) {
                    mergedById[id] = localPkg
                }
            }
        }

        pendingOverlay.deletes.forEach { delId ->
            mergedById.remove(delId)
        }
        pendingOverlay.upserts.forEach { (id, pkg) ->
            mergedById[id] = pkg
        }

        val allMerged = mergedById.values.toList()
        val nextInbound = allMerged.filter { it.historyTime.isNullOrBlank() && it.status != "WYDANE" }
        val nextHistory = allMerged.filter { !it.historyTime.isNullOrBlank() || it.status == "WYDANE" }
        val nextAcked = if (pendingOverlay.clearAllPending) emptyList() else remote

        return MergedPackageSnapshot(
            inbound = nextInbound,
            history = nextHistory,
            acknowledged = nextAcked
        )
    }
}

object FirestoreDatabaseProvider {
    private const val DEFAULT_DATABASE_ID = "ai-studio-android-kapiklus-a53d2bc4-a764-447b-bb6b-2f91d7386fe8"
    private val instances = mutableMapOf<String, FirebaseFirestore>()

    @Synchronized
    fun getDatabase(context: Context? = null): FirebaseFirestore {
        val dbName = getActiveDatabaseName(context)
        context?.let { com.example.FirebaseAppBootstrap.initialize(it) }
        instances[dbName]?.let { return it }
        val firestore = runCatching {
            val app = context?.let { FirebaseApp.getApps(it.applicationContext).firstOrNull() } ?: FirebaseApp.getInstance()
            FirebaseFirestore.getInstance(app, dbName)
        }.getOrElse {
            FirebaseFirestore.getInstance(dbName)
        }
        instances[dbName] = firestore
        return firestore
    }

    fun getActiveDatabaseName(context: Context? = null): String {
        val fromRes = context?.let {
            runCatching { it.getString(R.string.firestore_database_id) }.getOrNull()
        }?.trim()
        return if (!fromRes.isNullOrBlank()) fromRes else DEFAULT_DATABASE_ID
    }
}

fun getActiveDatabaseName(context: Context? = null): String = FirestoreDatabaseProvider.getActiveDatabaseName(context)

@Serializable
data class ZebraPrinterProfile(
    val id: String = "default",
    val name: String = "Default",
    val ipAddress: String = "192.168.1.100",
    val port: Int = 9100,
    val isBuiltIn: Boolean = false
)

@Serializable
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

@Serializable
enum class BannerVisualStyle { PLAIN_BOLD, INVERTED_SOLID, BORDERED }

@Serializable
enum class LabelBlockType { HEADER_BANNER, KEY_VALUE_ROW, BARCODE, TEXT }

@Serializable
enum class LabelTextAlign { LEFT, CENTER, RIGHT }

@Serializable
enum class LabelFontSize { XS, S, M, L, XL }

@Serializable
enum class LabelBorderStyle { NONE, THIN, THICK, DOUBLE }

@Serializable
enum class LabelDensityPreset { COMPACT, STANDARD, RELAXED }

@Serializable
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

@Serializable
data class CustomLabelDesign(
    val borderStyle: LabelBorderStyle = LabelBorderStyle.THIN,
    val marginDots: Int = 22,
    val density: LabelDensityPreset = LabelDensityPreset.COMPACT,
    val blocks: List<LabelBlock> = emptyList()
)

@Serializable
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
