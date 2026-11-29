package com.example.data

import com.example.util.FileImportHelper
import java.util.Locale

data class AwbValidationResult(
    val valid: Boolean,
    val carrier: String?,
    val cleanedAwb: String
)

data class ParsedPackageEntry(
    val awb: String,
    val colli: Int? = null,
    val weight: Double? = null,
    val dest: String = "BRAK",
    val status: String = "OCZEKIWANIE",
    val awbSource: String = "OCR",
    val colliSource: String = "NONE",
    val weightSource: String = "NONE",
    val carrier: String = "UNKNOWN",
    val confidence: Double = 1.0,
    val score: Int = 100,
    val rejectionReason: String? = null
)

/**
 * TrackingCandidate represents an individual tracking number candidate
 * extracted from OCR text, barcodes, or vision analysis.
 */
data class TrackingCandidate(
    val carrier: String = "UNKNOWN", // "FEDEX" | "DHL" | "UNKNOWN"
    val trackingNumber: String = "",
    val confidence: Double = 0.0,    // 0.0 to 1.0
    val score: Int = 0,             // 0 to 100
    val source: String = "OCR_TEXT", // "OCR_TEXT" | "BARCODE" | "VISION" | "MANUAL"
    val context: String? = null,
    val rejectionReason: String? = null,
    val isValid: Boolean = false,
    val colli: Int? = null,
    val weight: Double? = null,
    val dest: String = "BRAK"
) {
    val contextExcerpt: String
        get() = context ?: ""
}

/**
 * Comprehensive debug report of OCR and parser execution.
 */
data class OcrParsingDebugReport(
    val detectedCarrier: String = "UNKNOWN",
    val carrierConfidence: Double = 0.0,
    val rawTextSnippet: String = "",
    val allCandidates: List<TrackingCandidate> = emptyList(),
    val selectedCandidate: TrackingCandidate? = null,
    val statusSummary: String = "",
    val timestamp: Long = System.currentTimeMillis()
) {
    val chosenTrackingNumber: String?
        get() = selectedCandidate?.takeIf { it.isValid }?.trackingNumber
}

object AwbValidator {

    private fun logDebug(tag: String, msg: String) {
        try {
            android.util.Log.d(tag, msg)
        } catch (_: Throwable) {
            println("[$tag] $msg")
        }
    }

    /**
     * Cleans and normalizes an AWB tracking number, handling carrier-specific
     * prefixes (e.g. "4B", "JJD", "JD", AIM identifiers "]C1"), suffixes (e.g. "0430D"),
     * GS1 Application Identifiers ((420), (91), (00)), separators, and GS1 barcode extraction.
     */
    fun cleanAwb(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        var trimmed = raw.trim().uppercase(Locale.getDefault())
        if (trimmed.isBlank()) return ""

        // Extract tracking number if inside a URL / link (e.g. tracking-id=1234567890 or trknbr=123456789012)
        val urlMatch = Regex("(?i)(?:tracking-id|tracking_id|trknbr|tracknum|awb|tracknumber|trackingnumber|track)=([A-Za-z0-9]+)").find(trimmed)
        if (urlMatch != null) {
            val urlCandidate = urlMatch.groupValues[1]
            val cleanedCandidate = cleanAwb(urlCandidate)
            if (cleanedCandidate.length in listOf(10, 12, 15, 20, 22)) {
                return cleanedCandidate
            }
        }

        // Strip AIM symbology identifiers (e.g. ]C1, ]e0, ]d2, ]Q3 commonly emitted by 2D/1D scanners)
        trimmed = trimmed.replace(Regex("^\\][A-Za-z0-9]{2}"), "")

        // Remove GS1 parentheses format e.g. (420)12345(91)1234567890 -> 42012345911234567890
        trimmed = trimmed.replace(Regex("[()\\[\\]{}'\"]"), "")

        // Remove common separators (spaces, dashes, underscores, dots, colons)
        val compact = trimmed.replace(Regex("[\\s\\-_.:;/]+"), "")

        // Strip DHL JJD / JD / (J)JD prefix (e.g. JJD0123456789 -> 0123456789 or 1234567890)
        val jjdMatch = Regex("^(?:JJD|JD|J)(\\d{10,22})$").find(compact)
        if (jjdMatch != null) {
            val digits = jjdMatch.groupValues[1]
            if (digits.length == 10 || digits.length in listOf(12, 15, 20, 22)) {
                return digits
            }
            if (digits.length > 10) {
                return digits.takeLast(10)
            }
        }

        // Exact match with optional 4B prefix or 0430D / 0430 / 0431 suffix
        val exactMatch = Regex("^(?:4B)?(\\d{10}|\\d{12}|\\d{15}|\\d{20}|\\d{22})(?:0430D|0430|0431)?$").find(compact)
        if (exactMatch != null) {
            return exactMatch.groupValues[1]
        }

        // DHL 420 Postal Routing filter: 420 + PostalCode + 10-digit AWB
        val dhl420Match = Regex("^420\\d{3,6}(\\d{10})$").find(compact)
        if (dhl420Match != null) {
            return dhl420Match.groupValues[1]
        }

        // Search for runs of 10 or more digits
        val digitRuns = Regex("\\d{10,}").findAll(compact).map { it.value }.toList()
        if (digitRuns.isNotEmpty()) {
            val lastRun = digitRuns.last()

            // Standard carrier lengths (FedEx: 12, DHL: 10, Extended: 15, 20, 22)
            if (listOf(12, 10, 15, 20, 22).contains(lastRun.length)) {
                return lastRun
            }

            // Complex GS1 codes (>22 digits) - extract tail matching valid AWB length
            if (lastRun.length > 22) {
                for (len in listOf(12, 10, 15, 20, 22)) {
                    val candidate = lastRun.takeLast(len)
                    if (Regex("^\\d+$").matches(candidate)) return candidate
                }
            }

            // Other runs >= 10 digits: preserve exact 12-digit FedEx, never truncate to 10
            if (lastRun.length >= 10) {
                if (lastRun.length == 12) {
                    return lastRun
                } else if (lastRun.length in 13..14) {
                    return lastRun.takeLast(12)
                } else if (lastRun.length == 11) {
                    return lastRun.takeLast(10)
                }
                return lastRun.takeLast(minOf(lastRun.length, 22))
            }
        }

        // Fallback: strip non-alphanumeric characters
        return compact.replace(Regex("[^A-Z0-9]"), "")
    }

    /**
     * Specialized DHL scan filter: extracts and validates strictly 10-digit DHL Express AWB.
     */
    fun cleanDhlOnly(raw: String?): String? {
        val cleaned = cleanAwb(raw)
        if (Regex("^\\d{10}$").matches(cleaned)) {
            return cleaned
        }
        val tenDigitMatch = Regex("\\b\\d{10}\\b").find(cleaned)
        if (tenDigitMatch != null) {
            return tenDigitMatch.value
        }
        return null
    }

    fun isDhl(raw: String?): Boolean {
        val cleaned = cleanAwb(raw)
        return Regex("^\\d{10}$").matches(cleaned)
    }

    fun isFedEx(raw: String?): Boolean {
        val cleaned = cleanAwb(raw)
        return Regex("^(\\d{12}|\\d{15}|\\d{20}|\\d{22})$").matches(cleaned)
    }

    /**
     * Validates carrier length and format requirements:
     * - DHL Express: Exactly 10 digits
     * - FedEx Cargo: 12, 15, 20, or 22 digits
     */
    fun validateAwbCarrier(rawAwb: String?): AwbValidationResult {
        val cleaned = cleanAwb(rawAwb)
        if (Regex("^\\d{10}$").matches(cleaned)) {
            return AwbValidationResult(valid = true, carrier = "DHL", cleanedAwb = cleaned)
        }
        if (Regex("^(\\d{12}|\\d{15}|\\d{20}|\\d{22})$").matches(cleaned)) {
            return AwbValidationResult(valid = true, carrier = "FEDEX", cleanedAwb = cleaned)
        }
        return AwbValidationResult(valid = false, carrier = null, cleanedAwb = cleaned)
    }

    /**
     * Validates a TrackingCandidate before it can be written to the database.
     * Rejects candidates with low confidence, invalid length for the carrier,
     * or those originating from non-tracking fields (phone, reference, postal, date, etc.).
     */
    fun validateTrackingCandidate(candidate: TrackingCandidate): Boolean {
        if (candidate.trackingNumber.isBlank()) return false
        val clean = cleanAwb(candidate.trackingNumber)
        if (clean.isBlank()) return false

        // Accept any digit sequence from 8 to 24 digits as a valid tracking candidate (less restrictive for various couriers & photo labels)
        val isValidLength = clean.length in 8..24 && clean.all { it.isDigit() } || (clean.length in 10..22)

        if (!isValidLength) return false

        // In manual mode, format length is sufficient
        if (candidate.source == "MANUAL") {
            return true
        }

        // Must not have an explicit critical rejection reason (allow minor notes)
        if (!candidate.rejectionReason.isNullOrBlank() && candidate.score < 30) {
            return false
        }

        // Confidence and score thresholds (lowered from 50 to 30 for photo OCR robustness)
        val effectiveConfidence = if (candidate.confidence > 0.0) candidate.confidence else (candidate.score / 100.0)
        if (candidate.score < 30 || effectiveConfidence < 0.30) {
            return false
        }

        return candidate.isValid || candidate.score >= 40
    }

    fun normalizeSectorName(raw: String?): String {
        if (raw.isNullOrBlank()) return "BRAK"
        val s = raw.uppercase(Locale.getDefault()).trim()
        if (s.contains("PANTONERO") || s.contains("PATON") || s.contains("PATTON") || s.contains("INCORA")) return "PATON"
        if (s.contains("B25")) return "B25"
        if (s.contains("B10")) return "B10"
        if (s.contains("WC")) return "WC"
        return "BRAK"
    }

    fun normalizePackageStatus(rawStatus: String?): String {
        if (rawStatus.isNullOrBlank()) return "OCZEKIWANIE"
        val raw = rawStatus.uppercase(Locale.getDefault()).trim()
        val compact = raw.replace(Regex("[.\\s\\-_/]+"), "")
        if (compact.contains("ZOSTAJ") || compact.contains("STAY") || compact.contains("STAN")) return "ZOSTAJE"
        if (compact.contains("WYDAN") || compact.contains("SEKTOR") || compact.contains("DONE")) return "WYDANE"
        return "OCZEKIWANIE"
    }

    /**
     * Sanitizes and validates a PackageModel before ingestion.
     * Returns null if the tracking number fails carrier or candidate validation.
     */
    fun sanitizePackageForIngestion(pkg: PackageModel): PackageModel? {
        val validation = validateAwbCarrier(pkg.awb.ifEmpty { pkg.id })
        if (!validation.valid) return null
        val cleanAwb = validation.cleanedAwb
        val candidate = TrackingCandidate(
            carrier = validation.carrier ?: "UNKNOWN",
            trackingNumber = cleanAwb,
            confidence = 1.0,
            score = 100,
            source = "MANUAL",
            isValid = true
        )
        if (!validateTrackingCandidate(candidate)) return null
        return pkg.copy(
            id = cleanAwb,
            awb = cleanAwb,
            dest = normalizeSectorName(pkg.dest),
            status = normalizePackageStatus(pkg.status)
        )
    }

    fun extractWeightFromText(text: String): Double? {
        if (text.isBlank()) return null

        // 1. Explicit keyword + value + optional kg unit (e.g. "waga: 14.5 kg", "gross wgt: 25 kg", "masa: 12.5")
        val keywordPattern = Regex("(?i)(?:gross\\s*weight|actual\\s*weight|total\\s*weight|act\\.?\\s*wgt\\.?|gross\\s*wgt\\.?|act\\.?\\s*weight|waga\\s*brutto|waga\\s*netto|masabrut|masa\\s*\\[?kg\\]?|waga|weight|wgt\\.?|wght\\.?|masa|gross|brutto)[\"':=\\s\\-_/]*([0-9]+(?:[.,][0-9]+)?)\\s*(?:kg|kgs|kilo|kilogramy)?")
        keywordPattern.find(text)?.let { m ->
            val numStr = m.groupValues[1].replace(",", ".")
            val w = numStr.toDoubleOrNull()
            if (w != null && w > 0.0 && w <= 2500.0) return w
        }

        // 2. Value with explicit KG unit (e.g. "12.5kg", "40 kg")
        val unitPattern = Regex("(?i)\\b([0-9]+(?:[.,][0-9]+)?)\\s*(?:kg|kgs|kilo|kilogramy)\\b")
        unitPattern.find(text)?.let { m ->
            val numStr = m.groupValues[1].replace(",", ".")
            val w = numStr.toDoubleOrNull()
            if (w != null && w > 0.0 && w <= 2500.0) return w
        }

        // 3. Unit prefix pattern (e.g. "kg: 14.5")
        val unitPrefixPattern = Regex("(?i)(?:kg|kgs|kilo)[\"':=\\s\\-_]+([0-9]+(?:[.,][0-9]+)?)")
        unitPrefixPattern.find(text)?.let { m ->
            val numStr = m.groupValues[1].replace(",", ".")
            val w = numStr.toDoubleOrNull()
            if (w != null && w > 0.0 && w <= 2500.0) return w
        }

        // 4. Decimal number in context (e.g. "14.5", "0.8") - strictly exclude comma-separated lists like ,2,30 or 1,2,3
        val decimalPattern = Regex("(?<![\\d/,.-])\\b([0-9]{1,3}[.,][0-9]{1,3})\\b(?![/,.-]\\d)")
        for (m in decimalPattern.findAll(text)) {
            val numStr = m.groupValues[1].replace(",", ".")
            val w = numStr.toDoubleOrNull()
            if (w != null && w > 0.0 && w <= 2500.0) {
                return w
            }
        }

        return null
    }

    fun extractColliFromText(text: String): Int? {
        if (text.isBlank()) return null

        // 1. Ratio pattern with keywords (e.g. "Piece 1 of 3", "Colli 1/4", "Sztuk: 2 z 5")
        val ratioKeywordPattern = Regex("(?i)(?:total\\s*pieces|total\\s*pcs|piece|pieces|pcs|pce|colli|liczbaopa|ilość\\s*paczek|ilość\\s*sztuk|ilość|ilosc|liczba\\s*paczek|sztuk|szt|pkg|pkgs|packages|paczki)[\"':=\\s\\-_]*(\\d+)\\s*(?:of|z|\\/|\\\\)\\s*(\\d+)")
        ratioKeywordPattern.find(text)?.let { m ->
            val total = m.groupValues[2].toIntOrNull() ?: m.groupValues[1].toIntOrNull()
            if (total != null && total in 1..999) return total
        }

        // 2. Ratio without keyword (e.g. "1/3", "1 of 5")
        val genericRatioPattern = Regex("(?i)\\b(\\d+)\\s*(?:of|z|\\/|\\\\)\\s*(\\d+)\\b")
        for (m in genericRatioPattern.findAll(text)) {
            val current = m.groupValues[1].toIntOrNull()
            val total = m.groupValues[2].toIntOrNull()
            if (total != null && current != null && current <= total && total in 1..99) {
                return total
            }
        }

        // 3. Keyword + Number (e.g. "Colli: 4", "Ilość: 3", "Pieces 5", "QTY: 2")
        val keywordPattern = Regex("(?i)(?:total\\s*pieces|total\\s*pcs|pieces|piece|pcs|pce|colli|liczbaopa|liczba\\s*opakowań|ilość\\s*paczek|ilość\\s*sztuk|ilość|ilosc|liczba\\s*paczek|sztuk|szt|pkg|pkgs|packages|paczki|qty|qta|pack)[\"':=\\s\\-_]+(\\d+)\\b")
        keywordPattern.find(text)?.let { m ->
            val c = m.groupValues[1].toIntOrNull()
            if (c != null && c in 1..999) return c
        }

        // 4. Number + Unit (e.g. "3 pcs", "4 szt", "2x", "5 colli")
        val numberUnitPattern = Regex("(?i)\\b(\\d+)\\s*(?:pcs|pce|szt|sztuk|sztuki|colli|pkgs|packages|paczki|paczek|opa|opak|x)\\b")
        numberUnitPattern.find(text)?.let { m ->
            val c = m.groupValues[1].toIntOrNull()
            if (c != null && c in 1..999) return c
        }

        return null
    }

    /**
     * Detects carrier from document text.
     */
    fun detectCarrier(fullText: String): Pair<String, Double> {
        val upper = fullText.uppercase(Locale.getDefault())
        var fedexScore = 0
        var dhlScore = 0

        // FedEx Indicators
        if (upper.contains("FEDEX")) fedexScore += 50
        if (upper.contains("FEDERAL EXPRESS")) fedexScore += 50
        if (upper.contains("FEDEX EXPRESS")) fedexScore += 60
        if (upper.contains("FEDEX GROUND")) fedexScore += 60
        if (upper.contains("TRK#") || upper.contains("TRK #")) fedexScore += 30
        if (upper.contains("PACKAGE SERVICE GUIDE")) fedexScore += 20
        if (upper.contains("FORM ID")) fedexScore += 10
        if (upper.contains("AIRBILL")) fedexScore += 15
        if (upper.contains("7948") || upper.contains("8748")) fedexScore += 20

        // DHL Indicators
        if (upper.contains("DHL")) dhlScore += 50
        if (upper.contains("DHL EXPRESS")) dhlScore += 60
        if (upper.contains("WAYBILL")) dhlScore += 35
        if (upper.contains("AIR WAYBILL")) dhlScore += 30
        if (upper.contains("DEUTSCHE POST")) dhlScore += 30
        if (upper.contains("JJD") || upper.contains("JD01")) dhlScore += 30
        if (Regex("\\b47\\d{6}14\\b").containsMatchIn(upper)) dhlScore += 40

        return when {
            fedexScore > dhlScore && fedexScore >= 20 -> Pair("FEDEX", minOf(1.0, fedexScore / 100.0))
            dhlScore > fedexScore && dhlScore >= 20 -> Pair("DHL", minOf(1.0, dhlScore / 100.0))
            fedexScore == dhlScore && fedexScore >= 20 -> Pair("UNKNOWN", 0.5)
            else -> Pair("UNKNOWN", 0.0)
        }
    }

    /**
     * Evaluates a single raw digit candidate in its document context and assigns score, confidence, and rejection reasons.
     */
    fun evaluateCandidate(
        rawNumber: String,
        lineContext: String,
        surroundingContext: String,
        detectedCarrier: String,
        source: String = "OCR_TEXT"
    ): TrackingCandidate {
        val clean = cleanAwb(rawNumber)
        val lineUpper = lineContext.uppercase(Locale.getDefault())
        val windowUpper = surroundingContext.uppercase(Locale.getDefault())

        val isValidLength = clean.length in 8..24 && clean.all { it.isDigit() }

        // Initial Carrier Assignment
        val candidateCarrier = when {
            clean.length == 10 && (detectedCarrier == "DHL" || detectedCarrier == "UNKNOWN") -> "DHL"
            clean.length in listOf(12, 15, 20, 22) && (detectedCarrier == "FEDEX" || detectedCarrier == "UNKNOWN") -> "FEDEX"
            clean.length == 10 -> "DHL"
            clean.length in listOf(12, 15, 20, 22) -> "FEDEX"
            else -> if (detectedCarrier.isNotBlank() && detectedCarrier != "UNKNOWN") detectedCarrier else "UNKNOWN"
        }

        // Check if length is completely invalid
        if (!isValidLength) {
            return TrackingCandidate(
                carrier = candidateCarrier,
                trackingNumber = clean,
                confidence = 0.0,
                score = 0,
                source = source,
                context = lineContext.take(100),
                rejectionReason = "Nieprawidłowa długość dla numeru śledzenia. Długość: ${clean.length}",
                isValid = false
            )
        }

        var score = 30 // Initial confidence simply for having valid length (10, 12, 15, 20, 22 digits)
        var rejectionReason: String? = null

        // If we can extract package details from the context, this is almost certainly a valid manifest line
        val extractedColli = extractColliFromText(lineContext) ?: extractColliFromText(surroundingContext)
        val extractedWeight = extractWeightFromText(lineContext) ?: extractWeightFromText(surroundingContext)
        if (extractedColli != null) score += 15
        if (extractedWeight != null) score += 15

        // 1. Context Keyword Matching (High Positive)
        val hasDirectTrackingKeyword = Regex("(?i)(?:\\btrk[#:]?|\\btrk\\s*[#:]|\\btracking(?:\\s*(?:#|no|number|:))?|\\bwaybill\\b|\\bair\\s*waybill\\b|\\bawb\\b|\\bhawb\\b|\\bmawb\\b|\\bairbill\\b)")
            .containsMatchIn(lineUpper)

        val hasWindowTrackingKeyword = Regex("(?i)(?:\\btrk[#:]?|\\btrk\\s*[#:]|\\btracking(?:\\s*(?:#|no|number|:))?|\\bwaybill\\b|\\bair\\s*waybill\\b|\\bawb\\b|\\bhawb\\b)")
            .containsMatchIn(windowUpper)

        if (hasDirectTrackingKeyword) {
            score += 70
        } else if (hasWindowTrackingKeyword) {
            score += 40
        }

        // 2. Carrier alignment bonus
        val is10D = clean.length == 10
        val isExtD = clean.length in listOf(12, 15, 20, 22)
        if (detectedCarrier == "FEDEX" && isExtD) {
            score += 25
        } else if (detectedCarrier == "DHL" && is10D) {
            score += 25
        }

        // 3. Known carrier pattern bonuses
        if (clean.startsWith("7948") && clean.length == 12) {
            score += 15 // Standard FedEx Express sample series
        } else if (clean.startsWith("8748") && clean.length == 12) {
            score += 15
        }
        if (clean.startsWith("47") && clean.endsWith("14") && clean.length == 10) {
            score += 20 // DHL Express sample pattern
        }

        // 4. Source adjustments
        if (source == "BARCODE") {
            score += 30 // Barcodes are highly reliable indicators
            if (hasDirectTrackingKeyword || hasWindowTrackingKeyword) {
                score += 15
            }
        }

        // --- NEGATIVE REJECTION PATTERNS ---

        // A. Phone number check
        val phoneKeyword = Regex("(?i)\\b(?:tel|phone|telefon|kom|mob|mobile|fax|call|infolinia|helpdesk|contact|bok)\\b")
        if (phoneKeyword.containsMatchIn(lineUpper) || lineUpper.contains("+48") || clean.startsWith("0801") || clean.startsWith("801")) {
            score -= 80
            rejectionReason = "Numer telefonu / kontaktowy"
        }

        // B. Postal code / ZIP code check
        val zipKeyword = Regex("(?i)\\b(?:zip|postal|postcode|kod\\s*pocztowy|pl-\\d{2})\\b")
        if ((zipKeyword.containsMatchIn(lineUpper) || lineUpper.contains("KOD:") || Regex("\\b\\d{2}-\\d{3}\\b").containsMatchIn(lineUpper)) && !hasDirectTrackingKeyword) {
            score -= 80
            rejectionReason = "Kod pocztowy / ZIP code"
        }

        // C. Reference, PO, Order, Invoice, Part numbers
        val poKeyword = Regex("(?i)\\b(?:po|p\\.o|p/o|purchase\\s*order|ref|reference|order|inv|invoice|faktura|zamówienie|nr\\s*zlecenia|part|p/n|s/n|serial|nr\\s*ref)\\b")
        if (poKeyword.containsMatchIn(lineUpper) && !hasDirectTrackingKeyword) {
            score -= 75
            rejectionReason = "Numer referencyjny / PO / Zamówienie"
        }

        // D. Date / Timestamp sequences
        val dateKeyword = Regex("(?i)\\b(?:date|wystawiono|ship\\s*date|exp|delivery\\s*date|data\\s*nadania)\\b")
        if (dateKeyword.containsMatchIn(lineUpper) && !hasDirectTrackingKeyword) {
            score -= 70
            rejectionReason = "Data lub znacznik czasu"
        }

        // E. Monetary amounts / Currency
        val moneyKeyword = Regex("(?i)\\b(?:pln|eur|usd|gbp|cad|kwota|wartość|value|declared\\s*value|customs\\s*value|cena)\\b")
        if (moneyKeyword.containsMatchIn(lineUpper) && !hasDirectTrackingKeyword) {
            score -= 70
            rejectionReason = "Wartość celna / kwota walutowa"
        }

        // F. Tax ID / NIP / REGON / EORI / VAT
        val taxKeyword = Regex("(?i)\\b(?:nip|regon|vat|eori|tax\\s*id|id\\s*podatkowy)\\b")
        if (taxKeyword.containsMatchIn(lineUpper) && !hasDirectTrackingKeyword) {
            score -= 75
            rejectionReason = "Identyfikator podatkowy NIP/EORI/VAT"
        }

        // G. Routing / Ramp / Airport / Station / Form ID codes
        val routingKeyword = Regex("(?i)\\b(?:routing|ramp|ursa|gate|form(?:\\s*id)?|station|airport|dest\\s*code)\\b")
        if (routingKeyword.containsMatchIn(lineUpper) && !hasDirectTrackingKeyword) {
            score -= 60
            if (rejectionReason == null) rejectionReason = "Kod routingowy / rampa / oznaczenie stacji"
        }

        // H. Carrier mismatch penalties
        val is10 = clean.length == 10
        val isExt = clean.length in listOf(12, 15, 20, 22)
        if (detectedCarrier == "FEDEX" && is10 && !lineUpper.contains("DHL") && extractedColli == null && extractedWeight == null) {
            score -= 30
            if (rejectionReason == null) rejectionReason = "Format 10 cyfr (DHL) w dokumencie oznaczonym jako FedEx"
        }
        if (detectedCarrier == "DHL" && isExt && !lineUpper.contains("FEDEX") && extractedColli == null && extractedWeight == null) {
            score -= 30
            if (rejectionReason == null) rejectionReason = "Format 12 cyfr (FedEx) w dokumencie oznaczonym jako DHL"
        }

        // Final score and confidence clamping
        val finalScore = score.coerceIn(0, 100)
        val finalConfidence = finalScore / 100.0
        val isValidCandidate = finalScore >= 30 && (rejectionReason == null || finalScore >= 50)

        // Extract metadata if present
        val colli = extractColliFromText(lineContext) ?: extractColliFromText(surroundingContext)
        val weight = extractWeightFromText(lineContext) ?: extractWeightFromText(surroundingContext)
        val dest = normalizeSectorName(lineContext).takeIf { it != "BRAK" } ?: normalizeSectorName(surroundingContext)

        return TrackingCandidate(
            carrier = candidateCarrier,
            trackingNumber = clean,
            confidence = finalConfidence,
            score = finalScore,
            source = source,
            context = lineContext.take(120),
            rejectionReason = if (isValidCandidate) null else (rejectionReason ?: "Zbyt niski wskaźnik dopasowania kontekstu ($finalScore/100)"),
            isValid = isValidCandidate,
            colli = colli,
            weight = weight,
            dest = dest
        )
    }

    /**
     * Multi-stage parser: Extracts and scores all candidate numbers from OCR text and barcodes.
     */
    fun evaluateTrackingCandidates(
        fullText: String,
        barcodes: List<String> = emptyList(),
        source: String = "OCR_TEXT"
    ): List<TrackingCandidate> {
        val (detectedCarrier, _) = detectCarrier(fullText)
        val candidates = mutableListOf<TrackingCandidate>()
        val seenAwbs = mutableSetOf<String>()

        val lines = fullText.lines().map { it.trim() }.filter { it.isNotBlank() }

        // 1. Scan line by line for candidates
        for (i in lines.indices) {
            val line = lines[i]
            val startIdx = maxOf(0, i - 2)
            val endIdx = minOf(lines.size - 1, i + 2)
            val windowContext = lines.subList(startIdx, endIdx + 1).joinToString(" ")

            // Find all digit runs (10, 12, 15, 20, 22 digits or space-separated e.g. 7948 0175 0851 or 47 4503 5514)
            val fedexSpacedRuns = Regex("\\b\\d{4}[\\s-]\\d{4}[\\s-]\\d{4}\\b").findAll(line).map { it.value }
            val dhlSpacedRuns = Regex("\\b(?:\\d{2}[\\s-]\\d{4}[\\s-]\\d{4}|\\d{3}[\\s-]\\d{3}[\\s-]\\d{4}|\\d{4}[\\s-]\\d{3}[\\s-]\\d{3})\\b").findAll(line).map { it.value }
            val solidRuns = Regex("\\b\\d{10,22}\\b").findAll(line).map { it.value }

            val allLineRuns = (fedexSpacedRuns + dhlSpacedRuns + solidRuns).toList()
            for (rawRun in allLineRuns) {
                val clean = cleanAwb(rawRun)
                if (clean.length in listOf(10, 12, 15, 20, 22) && !seenAwbs.contains(clean)) {
                    val evaluated = evaluateCandidate(
                        rawNumber = clean,
                        lineContext = line,
                        surroundingContext = windowContext,
                        detectedCarrier = detectedCarrier,
                        source = source
                    )
                    candidates.add(evaluated)
                    seenAwbs.add(clean)
                }
            }
        }

        // 2. Scan Barcodes
        for (barcode in barcodes) {
            val clean = cleanAwb(barcode)
            if (clean.length in listOf(10, 12, 15, 20, 22) && !seenAwbs.contains(clean)) {
                val evaluated = evaluateCandidate(
                    rawNumber = clean,
                    lineContext = "KOD KRESKOWY: $barcode",
                    surroundingContext = fullText.take(300),
                    detectedCarrier = detectedCarrier,
                    source = "BARCODE"
                )
                candidates.add(evaluated)
                seenAwbs.add(clean)
            }
        }

        // Sort candidates by score descending
        return candidates.sortedByDescending { it.score }
    }

    /**
     * Executes the multi-stage OCR parser and builds a detailed debug report.
     */
    fun parseDocumentCandidatesWithDebug(
        fullText: String,
        barcodes: List<String> = emptyList()
    ): OcrParsingDebugReport {
        val (carrier, carrierConf) = detectCarrier(fullText)
        val allCandidates = evaluateTrackingCandidates(fullText, barcodes)

        // Select candidate with highest score (must be valid, or score >= 40 without rejection)
        val bestCandidate = allCandidates.firstOrNull { it.isValid }
            ?: allCandidates.firstOrNull { it.score >= 40 && it.rejectionReason == null }

        val summary = when {
            bestCandidate != null && bestCandidate.isValid ->
                "ZAAKCEPTOWANO AWB: ${bestCandidate.trackingNumber} (${bestCandidate.carrier}, score: ${bestCandidate.score}%)"
            bestCandidate != null ->
                "WYMAGA POTWIERDZENIA (Niski score: ${bestCandidate.score}%, ${bestCandidate.rejectionReason})"
            else ->
                "BRAK KANDYDATÓW AWB W DOKUMENCIE"
        }

        return OcrParsingDebugReport(
            detectedCarrier = carrier,
            carrierConfidence = carrierConf,
            rawTextSnippet = fullText.take(200),
            allCandidates = allCandidates,
            selectedCandidate = bestCandidate,
            statusSummary = summary
        )
    }

    /**
     * Splits a raw line into tokens using universal delimiters (spaces, tabs, semicolons, pipes, and non-decimal commas),
     * preserving decimal commas/dots in numbers where appropriate.
     */
    fun splitLineTokens(rawLine: String): MutableList<String> {
        val trimmed = rawLine.trim()
        if (trimmed.isBlank()) return mutableListOf()

        var normalized = trimmed

        // First: normalize quotes from Excel or CSV e.g. "111111111111","2","14,5"
        // Any comma inside quotes is a decimal comma or field value, replace with dot
        normalized = normalized.replace(Regex("\"([^\"]*)\"")) { match ->
            val inner = match.groupValues[1].replace(',', '.')
            inner
        }

        // 1. If line contains semicolons, tabs, or pipes, commas are decimal points in numbers (e.g. 1111111111;2;14,5)
        val hasSemicolonOrTab = normalized.contains(";") || normalized.contains("\t") || normalized.contains("|")
        if (hasSemicolonOrTab) {
            normalized = normalized.replace(Regex("(\\d),(\\d)"), "$1.$2")
            normalized = normalized.replace(Regex("[;|\t]+"), " ")
            normalized = normalized.replace(",", " ")
        } else {
            // Line has NO semicolons/tabs/pipes.
            // Explicit weight units with decimal commas e.g. 14,5 kg -> 14.5 kg
            normalized = normalized.replace(Regex("(?i)(\\b\\d+),(\\d+)\\s*(kg|kgs|kilo|lbs)\\b")) { match ->
                val intPart = match.groupValues[1]
                val decPart = match.groupValues[2]
                val unit = match.groupValues[3]
                "$intPart.$decPart $unit"
            }
            normalized = normalized.replace(Regex("(?i)\\b0,(\\d+)\\b"), "0.$1")

            // Multi-segment comma separated line e.g. 111111111111,2,14,5 (4 segments where 14,5 is weight)
            val commaParts = normalized.split(",")
            if (commaParts.size >= 4) {
                val p2 = commaParts[2].trim()
                val p3 = commaParts[3].trim()
                val p2IsInt = p2.matches(Regex("^\\d+$"))
                val p3IsInt = p3.matches(Regex("^\\d{1,3}(?:\\s+[A-Za-z]+)?$"))
                if (p2IsInt && p3IsInt) {
                    val p3Digits = Regex("^\\d{1,3}").find(p3)?.value ?: ""
                    val p3Rest = p3.substring(p3Digits.length)
                    val combinedWeight = "$p2.$p3Digits$p3Rest"
                    val newParts = mutableListOf<String>()
                    newParts.add(commaParts[0])
                    newParts.add(commaParts[1])
                    newParts.add(combinedWeight)
                    for (k in 4 until commaParts.size) {
                        newParts.add(commaParts[k])
                    }
                    normalized = newParts.joinToString(" ")
                } else {
                    normalized = normalized.replace(",", " ")
                }
            } else {
                // Space-separated decimal comma e.g. "111111111111 2 14,5" or "111111111111 14,5"
                normalized = normalized.replace(Regex("(?<=\\s)(\\d{1,4}),(\\d{1,3})(?=\\s|$)"), "$1.$2")
                normalized = normalized.replace(",", " ")
            }
        }

        val primaryTokens = normalized.split(Regex("\\s+"))
        
        val result = mutableListOf<String>()
        for (t in primaryTokens) {
            val cleanToken = t.trim().replace(Regex("^[\"'\\[\\](){}]+|[\"'\\[\\](){}]+$"), "")
            if (cleanToken.isNotBlank() && !FileImportHelper.isXmlGarbage(cleanToken)) {
                result.add(cleanToken)
            }
        }
        return result
    }

    /**
     * Parses a single structured line supporting all universal separator combinations:
     * - AWB colli weight (e.g. 111111111111 1 20, 111111111111,1,30, 111111111111;1;10, 111111111111|1|10)
     * - AWB colli (e.g. 111111111111;2, 111111111111 2, 111111111111,2, 111111111111|2)
     * - AWB only (e.g. 111111111111 -> colli defaults to obligatory 1, weight null)
     * - AWB sector (e.g. 111111111111 WC, 111111111111,WC, 111111111111;WC, 111111111111|WC, PATON, B25, B10)
     * - Status override (e.g. 111111111111;ZOSTAJE, 111111111111,OCZEKIWANIE)
     */
    fun parseSingleStructuredLine(rawLine: String, defaultStatus: String = "OCZEKIWANIE"): ParsedPackageEntry? {
        if (rawLine.isBlank() || FileImportHelper.isXmlGarbage(rawLine)) return null

        val tokens = splitLineTokens(rawLine)
        if (tokens.isEmpty()) return null

        // 1. Locate AWB token (Sliding Window to support space-separated AWBs like "7948 0175 0851")
        var awbFound: String? = null
        
        for (i in tokens.indices) {
            if (tokens[i].isBlank()) continue
            var candidate = ""
            for (j in i until minOf(tokens.size, i + 5)) {
                if (tokens[j].isBlank()) continue
                candidate += tokens[j]
                val validation = validateAwbCarrier(candidate)
                if (validation.valid && !FileImportHelper.isXmlGarbage(validation.cleanedAwb)) {
                    awbFound = validation.cleanedAwb
                    // Wipe the used tokens so they aren't parsed as weight/colli
                    for (k in i..j) {
                        tokens[k] = ""
                    }
                    break
                }
            }
            if (awbFound != null) break
        }

        if (awbFound == null) {
            val digitMatch = Regex("\\b\\d{10,22}\\b").find(rawLine.replace(" ", ""))
            if (digitMatch != null) {
                val validation = validateAwbCarrier(digitMatch.value)
                if (validation.valid) {
                    awbFound = validation.cleanedAwb
                    // Attempt to locate and wipe the matching token in raw list if it's a single token
                    for (i in tokens.indices) {
                        if (cleanAwb(tokens[i]) == awbFound) {
                            tokens[i] = ""
                            break
                        }
                    }
                }
            }
        }

        if (awbFound == null) return null

        // 2. Classify remaining tokens
        var destFound = "BRAK"
        var statusFound = defaultStatus
        var explicitColli: Int? = null
        var explicitWeight: Double? = null
        var colliSource = "NONE"
        var weightSource = "NONE"
        val remainingNumericTokens = mutableListOf<String>()

        for (i in tokens.indices) {
            val token = tokens[i]
            if (token.isBlank()) continue
            val uToken = token.uppercase(Locale.getDefault())

            // Status check
            if (uToken.contains("ZOSTAJ") || uToken == "STAN" || uToken == "STAY") {
                statusFound = "ZOSTAJE"
                continue
            }
            if (uToken.contains("OCZEK") || uToken.contains("WAIT") || uToken.contains("DOSTAW")) {
                statusFound = "OCZEKIWANIE"
                continue
            }
            if (uToken.contains("WYDAN")) {
                statusFound = "WYDANE"
                continue
            }

            // Sector check
            val normSector = normalizeSectorName(uToken)
            if (normSector != "BRAK") {
                destFound = normSector
                continue
            }

            // Explicit unit / keyword colli check (e.g. "2pcs", "3szt", "colli:2")
            if (token.matches(Regex("(?i)^\\d+\\s*(?:pcs|pce|szt|sztuk|colli|pkgs|packages|paczki|paczek)$"))) {
                val num = Regex("\\d+").find(token)?.value?.toIntOrNull()
                if (num != null && num in 1..999) {
                    explicitColli = num
                    colliSource = "PARSED"
                    continue
                }
            }

            // Explicit unit / keyword weight check (e.g. "20kg", "14.50kg", "12,5kgs", "weight:10")
            if (token.matches(Regex("(?i)^[0-9]+(?:[.,][0-9]+)?\\s*(?:kg|kgs|kilo|lbs)$"))) {
                val numStr = Regex("[0-9]+(?:[.,][0-9]+)?").find(token)?.value?.replace(',', '.')
                val num = numStr?.toDoubleOrNull()
                if (num != null && num > 0.0 && num <= 2500.0) {
                    explicitWeight = num
                    weightSource = "PARSED"
                    continue
                }
            }

            // General numeric token (e.g. "1", "20", "30", "10.5", "10,5")
            val cleanNumStr = token.replace(',', '.')
            if (cleanNumStr.matches(Regex("^[0-9]+(?:\\.[0-9]+)?$"))) {
                remainingNumericTokens.add(token)
            }
        }

        // 3. Resolve Colli and Weight from remaining numeric tokens
        if (explicitColli == null && explicitWeight == null) {
            if (remainingNumericTokens.size >= 3) {
                val n1 = remainingNumericTokens[1].toIntOrNull()
                val n2 = remainingNumericTokens[2].toIntOrNull()
                if (n1 != null && n2 != null && remainingNumericTokens[2].length <= 2) {
                    val combinedWeight = "$n1.${remainingNumericTokens[2]}".toDoubleOrNull()
                    if (combinedWeight != null) {
                        explicitColli = remainingNumericTokens[0].toIntOrNull() ?: 1
                        explicitWeight = combinedWeight
                        colliSource = "PARSED"
                        weightSource = "PARSED"
                    }
                }
            }
            if (explicitColli == null && explicitWeight == null && remainingNumericTokens.size >= 2) {
                // Heuristic: If we have multiple numbers, try to figure out which is colli and which is weight
                // Colli is usually an integer and usually smaller (e.g., 1-100). Weight can be decimal or large integer.
                val n0 = remainingNumericTokens[0].replace(',', '.').toDoubleOrNull()
                val n1 = remainingNumericTokens[1].replace(',', '.').toDoubleOrNull()
                
                if (n0 != null && n1 != null) {
                    val t0IsDecimal = remainingNumericTokens[0].contains('.') || remainingNumericTokens[0].contains(',')
                    val t1IsDecimal = remainingNumericTokens[1].contains('.') || remainingNumericTokens[1].contains(',')
                    
                    if (t0IsDecimal && !t1IsDecimal) {
                        explicitWeight = n0
                        explicitColli = n1.toInt()
                    } else if (!t0IsDecimal && t1IsDecimal) {
                        explicitColli = n0.toInt()
                        explicitWeight = n1
                    } else {
                        // Both integer or both decimal. Assume first is colli, second is weight (standard convention: AWB Colli Weight)
                        explicitColli = n0.toInt()
                        explicitWeight = n1
                    }
                    colliSource = "PARSED"
                    weightSource = "PARSED"
                }
            } else if (remainingNumericTokens.size == 1) {
                val t = remainingNumericTokens[0]
                val num = t.replace(',', '.').toDoubleOrNull()
                if (num != null) {
                    if (t.contains('.') || t.contains(',')) {
                        // Decimal value is definitely weight
                        explicitWeight = num
                        weightSource = "PARSED"
                        explicitColli = 1
                        colliSource = "DEFAULT"
                    } else {
                        // Integer value could be colli or weight.
                        // If it's a typical colli number (1-100), assume colli. Otherwise weight.
                        // But most systems output "AWB Colli" if there's only 1 number.
                        val asInt = num.toInt()
                        if (asInt in 1..999) {
                            explicitColli = asInt
                            colliSource = "PARSED"
                            explicitWeight = null
                        } else {
                            explicitWeight = num
                            weightSource = "PARSED"
                            explicitColli = 1
                            colliSource = "DEFAULT"
                        }
                    }
                }
            } else {
                // No numeric tokens provided -> default colli = 1 obligatory
                explicitColli = 1
                colliSource = "DEFAULT"
                explicitWeight = null
            }
        } else if (explicitColli == null && explicitWeight != null) {
            if (remainingNumericTokens.isNotEmpty()) {
                explicitColli = remainingNumericTokens[0].toIntOrNull()
                if (explicitColli != null) colliSource = "PARSED"
            } else {
                explicitColli = 1
                colliSource = "DEFAULT"
            }
        } else if (explicitColli != null && explicitWeight == null) {
            if (remainingNumericTokens.isNotEmpty()) {
                explicitWeight = remainingNumericTokens[0].replace(',', '.').toDoubleOrNull()
                if (explicitWeight != null) weightSource = "PARSED"
            }
        }

        // 4. Line-level contextual fallbacks if not yet resolved
        if (destFound == "BRAK") {
            val lineDest = normalizeSectorName(rawLine)
            if (lineDest != "BRAK") destFound = lineDest
        }
        if (explicitWeight == null) {
            extractWeightFromText(rawLine)?.let {
                explicitWeight = it
                weightSource = "LINE_OCR"
            }
        }
        if (explicitColli == null || colliSource == "DEFAULT") {
            extractColliFromText(rawLine)?.let {
                explicitColli = it
                colliSource = "LINE_OCR"
            }
        }

        // Obligatory minimum colli is 1
        val finalColli = maxOf(1, explicitColli ?: 1)

        return ParsedPackageEntry(
            awb = awbFound,
            colli = finalColli,
            weight = explicitWeight,
            dest = destFound,
            status = statusFound,
            awbSource = "TEXT",
            colliSource = colliSource,
            weightSource = weightSource,
            carrier = if (awbFound.length == 10) "DHL" else "FEDEX",
            confidence = 1.0,
            score = 100
        )
    }

    /**
     * Universal parser supporting email, Excel, and structured warehouse text.
     * Integrates candidate validation and multi-separator parsing (space, comma, semicolon, pipe).
     */
    fun extractPackageEntriesFromText(text: String?, defaultStatus: String = "OCZEKIWANIE"): List<ParsedPackageEntry> {
        if (text.isNullOrBlank()) return emptyList()

        val results = mutableListOf<ParsedPackageEntry>()
        val lines = text.split(Regex("[\\r\\n]+")).map { it.trim() }.filter { it.isNotBlank() }

        for (line in lines) {
            if (FileImportHelper.isXmlGarbage(line)) continue

            val entry = parseSingleStructuredLine(line, defaultStatus)
            if (entry != null) {
                results.add(entry)
            }
        }

        // Single label resolution
        if (results.size == 1) {
            val single = results[0]
            var finalWeight = single.weight
            var finalColli = single.colli ?: 1
            var finalWeightSource = single.weightSource
            var finalColliSource = single.colliSource
            var finalDest = single.dest

            if (finalWeight == null) {
                extractWeightFromText(text)?.let {
                    finalWeight = it
                    finalWeightSource = "OCR"
                }
            }
            if (single.colliSource == "DEFAULT" || single.colli == null) {
                extractColliFromText(text)?.let {
                    finalColli = it
                    finalColliSource = "OCR"
                }
            }
            if (finalDest == "BRAK") {
                val globalDest = normalizeSectorName(text)
                if (globalDest != "BRAK") finalDest = globalDest
            }

            return listOf(
                single.copy(
                    weight = finalWeight,
                    colli = finalColli,
                    dest = finalDest,
                    colliSource = finalColliSource,
                    weightSource = finalWeightSource
                )
            )
        }

        return results
    }

    /**
     * Smart full-document label extraction engine designed specifically for OCR text blocks & photos.
     * Evaluates candidates with high precision and rejects spurious numbers.
     */
    fun extractSmartPackageEntriesFromText(
        fullText: String,
        detectedAwbs: List<String> = emptyList(),
        defaultStatus: String = "OCZEKIWANIE"
    ): List<ParsedPackageEntry> {
        if (fullText.isBlank() && detectedAwbs.isEmpty()) return emptyList()

        val report = parseDocumentCandidatesWithDebug(fullText, detectedAwbs)
        val validCandidates = report.allCandidates.filter { it.isValid }

        if (validCandidates.isEmpty()) {
            // Check if there is a top candidate requiring confirmation
            val topCandidate = report.selectedCandidate
            if (topCandidate != null && topCandidate.score >= 40 && topCandidate.rejectionReason == null && topCandidate.trackingNumber.isNotBlank()) {
                val colli = topCandidate.colli ?: extractColliFromText(fullText)
                val weight = topCandidate.weight ?: extractWeightFromText(fullText)
                val dest = if (topCandidate.dest != "BRAK") topCandidate.dest else normalizeSectorName(fullText)
                return listOf(
                    ParsedPackageEntry(
                        awb = topCandidate.trackingNumber,
                        colli = colli,
                        weight = weight,
                        dest = dest,
                        status = "WYMAGA POTWIERDZENIA",
                        awbSource = topCandidate.source,
                        colliSource = if (colli != null) "OCR" else "NONE",
                        weightSource = if (weight != null) "OCR" else "NONE",
                        carrier = topCandidate.carrier,
                        confidence = topCandidate.confidence,
                        score = topCandidate.score,
                        rejectionReason = topCandidate.rejectionReason
                    )
                )
            }
            return emptyList()
        }

        // Return only the valid candidates
        return validCandidates.map { cand ->
            val colli = cand.colli ?: extractColliFromText(fullText)
            val weight = cand.weight ?: extractWeightFromText(fullText)
            val dest = if (cand.dest != "BRAK") cand.dest else normalizeSectorName(fullText)
            ParsedPackageEntry(
                awb = cand.trackingNumber,
                colli = colli,
                weight = weight,
                dest = dest,
                status = defaultStatus,
                awbSource = cand.source,
                colliSource = if (colli != null) "OCR" else "NONE",
                weightSource = if (weight != null) "OCR" else "NONE",
                carrier = cand.carrier,
                confidence = cand.confidence,
                score = cand.score
            )
        }
    }
}
