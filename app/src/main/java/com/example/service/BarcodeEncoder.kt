package com.example.service

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

@Serializable
enum class BarcodeSymbology(
    val title: String,
    val zplCommand: String,
    val description: String,
    val is2D: Boolean
) {
    CODE_128("CODE 128", "^BC", "Uniwersalny 1D (logistyka, AWB, GS1)", false),
    CODE_39("CODE 39", "^B3", "Magazyn, regały, indeksy A-Z / 0-9", false),
    EAN_13("EAN-13", "^BE", "Kod towarowy (12-13 cyfr z sumą)", false),
    ITF_14("ITF-14", "^B2", "Kartony zbiorcze i palety (cyfry)", false),
    QR_CODE("QR CODE", "^BQ", "Kod 2D na linki, dane WMS i AWB", true),
    DATA_MATRIX("DATA MATRIX", "^BX", "Kompaktowy kod 2D przemysłowy", true),
    PDF417("PDF417", "^B7", "Kod stosowy 2D dla długiego tekstu", true)
}

data class BarcodeValidationResult(
    val sanitizedValue: String,
    val isValid: Boolean,
    val statusMessage: String,
    val isDensityWarning: Boolean = false,
    val suggestedFixValue: String? = null
)

object BarcodeEncoder {

    private val code128Patterns = arrayOf(
        "212222", "222122", "222221", "121223", "121322", "131222", "122213", "122312", "132212", "221213",
        "221312", "231212", "112232", "122132", "122231", "113222", "123122", "123221", "223211", "221132",
        "221231", "213212", "223112", "312131", "311222", "321122", "321221", "312212", "322112", "322211",
        "212123", "212321", "232121", "111323", "131123", "131321", "112313", "132113", "132311", "211313",
        "231113", "231311", "112133", "112331", "132131", "113123", "113321", "133121", "313121", "211331",
        "231131", "213113", "213311", "213131", "311123", "311321", "331121", "312113", "312311", "332111",
        "314111", "221411", "431111", "111224", "111422", "121124", "121421", "141122", "141221", "112214",
        "112412", "122114", "122411", "142112", "142211", "241211", "221114", "413111", "241112", "134111",
        "111242", "121142", "121241", "114212", "124112", "124211", "411212", "421112", "421211", "212141",
        "214121", "412121", "111143", "111341", "131141", "114113", "114311", "411113", "411311", "113141",
        "114131", "311141", "411131", "211412", "211214", "211232", "2331112"
    )

    // Code 39: naprzemienne 9 elementów (5 pasków, 4 spacje): 1 = wąski, 2 = szeroki
    private val code39Patterns = mapOf(
        '0' to "111221211", '1' to "211211112", '2' to "112211112", '3' to "212211111",
        '4' to "111221112", '5' to "211221111", '6' to "112221111", '7' to "111211212",
        '8' to "211211211", '9' to "112211211", 'A' to "211112112", 'B' to "112112112",
        'C' to "212112111", 'D' to "111122112", 'E' to "211122111", 'F' to "112122111",
        'G' to "111112212", 'H' to "211112211", 'I' to "112112211", 'J' to "111122211",
        'K' to "211111122", 'L' to "112111122", 'M' to "212111121", 'N' to "111121122",
        'O' to "211121121", 'P' to "112121121", 'Q' to "111111222", 'R' to "211111221",
        'S' to "112111221", 'T' to "111121221", 'U' to "221111112", 'V' to "122111112",
        'W' to "222111111", 'X' to "121121112", 'Y' to "221121111", 'Z' to "122121111",
        '-' to "121111212", '.' to "221111211", ' ' to "122111211", '$' to "121212111",
        '/' to "121211121", '+' to "121112121", '%' to "111212121", '*' to "121121211"
    )

    // EAN-13 bitmaps (7 modułów na cyfrę, 0 = spacja, 1 = pasek)
    private val eanL = arrayOf(
        "0001101", "0011001", "0010011", "0111101", "0100011",
        "0110001", "0101111", "0111011", "0110111", "0001011"
    )
    private val eanG = arrayOf(
        "0100111", "0110011", "0011011", "0100001", "0011101",
        "0111001", "0000101", "0010001", "0001001", "0010111"
    )
    private val eanR = arrayOf(
        "1110010", "1100110", "1101100", "1000010", "1011100",
        "1001110", "1010000", "1000100", "1001000", "1110100"
    )
    private val eanParityByFirstDigit = arrayOf(
        "LLLLLL", "LLGLGG", "LLGGLG", "LLGGGL", "LGLLGG",
        "LGGLLG", "LGGGLL", "LGLGLG", "LGLGGL", "LGGLGL"
    )

    // Interleaved 2 of 5 (1 = wąski, 2 = szeroki)
    private val itfPatterns = arrayOf(
        "11221", "21112", "12112", "22111", "11212",
        "21211", "12211", "11122", "21121", "12121"
    )

    fun computeEan13CheckDigit(firstTwelveDigits: String): Int {
        val digits = firstTwelveDigits.filter { it.isDigit() }.take(12).padStart(12, '0')
        var sum = 0
        digits.forEachIndexed { idx, ch ->
            val d = ch - '0'
            sum += if (idx % 2 == 0) d else d * 3
        }
        return (10 - (sum % 10)) % 10
    }

    fun normalizeEan13(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return when {
            digits.length >= 13 -> {
                val base12 = digits.take(12)
                "$base12${computeEan13CheckDigit(base12)}"
            }
            digits.length == 12 -> "$digits${computeEan13CheckDigit(digits)}"
            digits.isEmpty() -> "5901234567893"
            else -> {
                val padded = digits.padEnd(12, '0')
                "$padded${computeEan13CheckDigit(padded)}"
            }
        }
    }

    fun normalizeItfDigits(raw: String): String {
        val digits = raw.filter { it.isDigit() }.ifEmpty { "10590123456789" }
        return if (digits.length % 2 == 1) "0$digits" else digits
    }

    fun sanitizeCode39(raw: String): String {
        val cleaned = raw.uppercase()
            .filter { it != '*' && code39Patterns.containsKey(it) }
        return cleaned.ifBlank { "WMS-01" }
    }

    fun sanitizeCode128(raw: String): String {
        val cleaned = ZebraZplService.transliteratePolishAscii(
            raw.replace("^", "").replace("~", "").trim()
        ).filter { it.code in 32..126 }
        return cleaned.ifBlank { "000000" }
    }

    fun sanitizeForZpl(symbology: BarcodeSymbology, raw: String): String {
        val trimmed = raw.replace("^", "").replace("~", "").trim()
        return when (symbology) {
            BarcodeSymbology.EAN_13 -> normalizeEan13(trimmed)
            BarcodeSymbology.ITF_14 -> normalizeItfDigits(trimmed)
            BarcodeSymbology.CODE_39 -> sanitizeCode39(trimmed)
            BarcodeSymbology.CODE_128 -> sanitizeCode128(trimmed)
            BarcodeSymbology.QR_CODE,
            BarcodeSymbology.DATA_MATRIX,
            BarcodeSymbology.PDF417 -> trimmed.ifBlank { "KAPIKLUSKA" }
        }
    }

    fun formatSerialToken(
        start: Int,
        step: Int,
        iterationIndex: Int,
        padDigits: Int
    ): String {
        val value = (start + (iterationIndex * step)).coerceAtLeast(0)
        val width = padDigits.coerceIn(1, 10)
        return value.toString().padStart(width, '0')
    }

    fun validateSymbologies(
        symbologies: List<BarcodeSymbology>,
        rawValue: String,
        labelWidthMm: Int,
        dpi: Int,
        moduleWidth: Int
    ): BarcodeValidationResult {
        if (symbologies.isEmpty()) {
            return BarcodeValidationResult(
                sanitizedValue = rawValue.trim(),
                isValid = false,
                statusMessage = "Wybierz typ kodu kreskowego"
            )
        }
        val results = symbologies.map {
            validateBarcodePayload(
                symbology = it,
                rawValue = rawValue,
                labelWidthMm = labelWidthMm,
                dpi = dpi,
                moduleWidth = moduleWidth
            )
        }
        val firstError = results.firstOrNull { !it.isValid }
        if (firstError != null) return firstError
        val firstWarn = results.firstOrNull { it.isDensityWarning }
        if (firstWarn != null) return firstWarn
        return if (results.size == 1) {
            results.first()
        } else {
            val names = symbologies.joinToString(" + ") { it.title }
            BarcodeValidationResult(
                sanitizedValue = results.first().sanitizedValue,
                isValid = true,
                statusMessage = "$names OK • ${rawValue.trim().length} znaków (${dpi} DPI)"
            )
        }
    }

    fun validateBarcodePayload(
        symbology: BarcodeSymbology,
        rawValue: String,
        labelWidthMm: Int,
        dpi: Int,
        moduleWidth: Int
    ): BarcodeValidationResult {
        val rawTrimmed = rawValue.trim()
        if (rawTrimmed.isEmpty()) {
            return BarcodeValidationResult(
                sanitizedValue = "",
                isValid = false,
                statusMessage = "Wpisz dane do zakodowania dla ${symbology.title} (pole nie może być puste)"
            )
        }

        val sanitized = sanitizeForZpl(symbology, rawValue)
        val dotsWidth = labelWidthMm.coerceIn(40, 168) * (if (dpi >= 300) 12 else 8)
        val usableDots = (dotsWidth - 64).coerceAtLeast(100)

        return when (symbology) {
            BarcodeSymbology.EAN_13 -> {
                val digitsOnly = rawValue.filter { it.isDigit() }
                val hasInvalidChars = rawValue.any { !it.isDigit() && !it.isWhitespace() }
                when {
                    hasInvalidChars -> BarcodeValidationResult(
                        sanitizedValue = sanitized,
                        isValid = false,
                        statusMessage = "EAN-13 przyjmuje wyłącznie cyfry (0–9)",
                        suggestedFixValue = sanitized
                    )
                    digitsOnly.length < 12 -> BarcodeValidationResult(
                        sanitizedValue = sanitized,
                        isValid = false,
                        statusMessage = "Wpisano ${digitsOnly.length}/12 cyfr — brakuje do pełnego EAN-13",
                        suggestedFixValue = digitsOnly.padEnd(12, '0') + computeEan13CheckDigit(digitsOnly.padEnd(12, '0'))
                    )
                    digitsOnly.length == 12 -> BarcodeValidationResult(
                        sanitizedValue = sanitized,
                        isValid = true,
                        statusMessage = "Auto-suma kontrolna: cyfra ${sanitized.last()}",
                        suggestedFixValue = sanitized
                    )
                    digitsOnly.length == 13 && digitsOnly != sanitized -> BarcodeValidationResult(
                        sanitizedValue = sanitized,
                        isValid = false,
                        statusMessage = "Błędna 13. cyfra kontrolna (powinno być ${sanitized.last()})",
                        suggestedFixValue = sanitized
                    )
                    else -> BarcodeValidationResult(
                        sanitizedValue = sanitized,
                        isValid = true,
                        statusMessage = "EAN-13 poprawny • 13 cyfr OK"
                    )
                }
            }
            BarcodeSymbology.ITF_14 -> {
                val digitsOnly = rawValue.filter { it.isDigit() }
                val hasLetters = rawValue.any { !it.isDigit() && !it.isWhitespace() }
                when {
                    hasLetters -> BarcodeValidationResult(
                        sanitizedValue = sanitized,
                        isValid = false,
                        statusMessage = "ITF-14 / I2of5 wymaga wyłącznie cyfr",
                        suggestedFixValue = sanitized
                    )
                    digitsOnly.length % 2 == 1 -> BarcodeValidationResult(
                        sanitizedValue = sanitized,
                        isValid = true,
                        statusMessage = "Nieparzysta długość — dodano wiodące 0 (${sanitized.length} cyfr)",
                        suggestedFixValue = sanitized
                    )
                    else -> {
                        val estWidth = (sanitized.length * 9 + 12) * moduleWidth
                        val dense = estWidth > usableDots
                        BarcodeValidationResult(
                            sanitizedValue = sanitized,
                            isValid = true,
                            isDensityWarning = dense,
                            statusMessage = if (dense) "Kod szeroki dla ${labelWidthMm}mm — zmniejsz moduł" else "ITF poprawny (${sanitized.length} cyfr)"
                        )
                    }
                }
            }
            BarcodeSymbology.CODE_39 -> {
                val upper = rawTrimmed.uppercase()
                val unsupported = upper.filter { it != '*' && !code39Patterns.containsKey(it) }
                val estWidth = ((sanitized.length + 2) * 13) * moduleWidth
                val dense = estWidth > usableDots
                if (unsupported.isNotEmpty()) {
                    BarcodeValidationResult(
                        sanitizedValue = sanitized,
                        isValid = false,
                        isDensityWarning = dense,
                        statusMessage = "Usunięto niedozwolone znaki Code 39 (dozwolone A-Z, 0-9, - . $ / + %)",
                        suggestedFixValue = sanitized
                    )
                } else {
                    BarcodeValidationResult(
                        sanitizedValue = sanitized,
                        isValid = true,
                        isDensityWarning = dense,
                        statusMessage = if (dense) "Uwaga: długi Code 39 — zmniejsz grubość modułu lub użyj Code 128" else "Code 39 poprawny • gotowy do skanu"
                    )
                }
            }
            BarcodeSymbology.CODE_128 -> {
                val hasZplDelimiters = rawTrimmed.contains('^') || rawTrimmed.contains('~')
                val hasNonAscii = rawTrimmed.any { it.code !in 32..126 }
                val clean128 = ZebraZplService.transliteratePolishAscii(
                    rawTrimmed.replace("^", "").replace("~", "")
                ).filter { it.code in 32..126 }
                val estWidth = (clean128.length * 11 + 35) * moduleWidth
                val dense = estWidth > usableDots

                when {
                    clean128.isEmpty() -> BarcodeValidationResult(
                        sanitizedValue = "",
                        isValid = false,
                        statusMessage = "Brak obsługiwanych znaków ASCII dla Code 128"
                    )
                    hasZplDelimiters || hasNonAscii -> BarcodeValidationResult(
                        sanitizedValue = clean128,
                        isValid = false,
                        isDensityWarning = dense,
                        statusMessage = if (hasZplDelimiters) {
                            "Code 128 nie może zawierać znaków sterujących ZPL (^ lub ~)"
                        } else {
                            "Code 128 wymaga znaków ASCII — wykryto znaki spoza standardu"
                        },
                        suggestedFixValue = clean128
                    )
                    clean128.length > 48 -> BarcodeValidationResult(
                        sanitizedValue = clean128,
                        isValid = false,
                        isDensityWarning = true,
                        statusMessage = "Za długi tekst dla Code 128 (${clean128.length} zn.) — użyj QR lub Data Matrix"
                    )
                    dense -> BarcodeValidationResult(
                        sanitizedValue = clean128,
                        isValid = true,
                        isDensityWarning = true,
                        statusMessage = "Uwaga: gęsty kod (${estWidth}px > ${usableDots}px) — zmniejsz moduł lub użyj QR/DM"
                    )
                    else -> BarcodeValidationResult(
                        sanitizedValue = clean128,
                        isValid = true,
                        statusMessage = "Code 128 OK • ${clean128.length} znaków (${dpi} DPI)"
                    )
                }
            }
            BarcodeSymbology.QR_CODE,
            BarcodeSymbology.DATA_MATRIX,
            BarcodeSymbology.PDF417 -> {
                val hasZplDelimiters = rawTrimmed.contains('^') || rawTrimmed.contains('~')
                val clean2D = rawTrimmed.replace("^", "").replace("~", "")
                val maxRec = when (symbology) {
                    BarcodeSymbology.DATA_MATRIX -> 120
                    BarcodeSymbology.PDF417 -> 260
                    else -> 320
                }
                val hardMax = when (symbology) {
                    BarcodeSymbology.DATA_MATRIX -> 500
                    BarcodeSymbology.PDF417 -> 800
                    else -> 1200
                }
                when {
                    clean2D.isEmpty() -> BarcodeValidationResult(
                        sanitizedValue = "",
                        isValid = false,
                        statusMessage = "Brak poprawnych danych dla ${symbology.title}"
                    )
                    hasZplDelimiters -> BarcodeValidationResult(
                        sanitizedValue = clean2D,
                        isValid = false,
                        statusMessage = "${symbology.title}: wykryto znaki sterujące ZPL (^ lub ~)",
                        suggestedFixValue = clean2D
                    )
                    clean2D.length > hardMax -> BarcodeValidationResult(
                        sanitizedValue = clean2D,
                        isValid = false,
                        isDensityWarning = true,
                        statusMessage = "${symbology.title}: przekroczono limit czytelności (${clean2D.length}/$hardMax znaków)"
                    )
                    clean2D.length > maxRec -> BarcodeValidationResult(
                        sanitizedValue = clean2D,
                        isValid = true,
                        isDensityWarning = true,
                        statusMessage = "${symbology.title}: dużo znaków (${clean2D.length}) — upewnij się co do rozmiaru modułu"
                    )
                    else -> BarcodeValidationResult(
                        sanitizedValue = clean2D,
                        isValid = true,
                        statusMessage = "${symbology.title} OK • ${clean2D.length} znaków (${dpi} DPI)"
                    )
                }
            }
        }
    }

    /**
     * Zwraca listę szerokości naprzemiennych [pasek, spacja, pasek, spacja...] w jednostkach modułu X
     * dla rzeczywistych standardów Code 128B, Code 39, EAN-13 i ITF-14.
     */
    fun encode1DBars(symbology: BarcodeSymbology, rawValue: String): List<Int> {
        val data = sanitizeForZpl(symbology, rawValue)
        return when (symbology) {
            BarcodeSymbology.CODE_128 -> encodeCode128B(data)
            BarcodeSymbology.CODE_39 -> encodeCode39(data)
            BarcodeSymbology.EAN_13 -> encodeEan13(data)
            BarcodeSymbology.ITF_14 -> encodeItf(data)
            else -> encodeCode128B(data)
        }
    }

    private fun encodeCode128B(data: String): List<Int> {
        val result = mutableListOf<Int>()
        fun appendPattern(patternIdx: Int) {
            code128Patterns[patternIdx.coerceIn(0, 106)].forEach { ch ->
                result.add(ch - '0')
            }
        }
        appendPattern(104) // Start Code B
        var checksum = 104
        data.forEachIndexed { idx, ch ->
            val ascii = ch.code.coerceIn(32, 127)
            val codeVal = ascii - 32
            checksum += (idx + 1) * codeVal
            appendPattern(codeVal)
        }
        appendPattern(checksum % 103)
        appendPattern(106) // Stop
        return result
    }

    private fun encodeCode39(data: String): List<Int> {
        val result = mutableListOf<Int>()
        val full = "*$data*"
        full.forEachIndexed { index, ch ->
            val pattern = code39Patterns[ch] ?: code39Patterns['-']!!
            pattern.forEach { digit ->
                result.add(if (digit == '2') 2 else 1)
            }
            if (index < full.lastIndex) {
                result.add(1) // inter-character narrow space
            }
        }
        return result
    }

    private fun encodeEan13(data: String): List<Int> {
        val ean = normalizeEan13(data)
        val firstDigit = (ean[0] - '0').coerceIn(0, 9)
        val parity = eanParityByFirstDigit[firstDigit]
        val bits = StringBuilder("101") // Left guard
        for (i in 1..6) {
            val d = (ean[i] - '0').coerceIn(0, 9)
            bits.append(if (parity[i - 1] == 'L') eanL[d] else eanG[d])
        }
        bits.append("01010") // Center guard
        for (i in 7..12) {
            val d = (ean[i] - '0').coerceIn(0, 9)
            bits.append(eanR[d])
        }
        bits.append("101") // Right guard

        // Zamiana ciągu bitów na listę naprzemiennych [pasek, spacja, ...]
        val runs = mutableListOf<Int>()
        var currentBit = '1'
        var count = 0
        for (b in bits.toString()) {
            if (b == currentBit) {
                count++
            } else {
                runs.add(count)
                currentBit = b
                count = 1
            }
        }
        if (count > 0) runs.add(count)
        return runs
    }

    private fun encodeItf(data: String): List<Int> {
        val digits = normalizeItfDigits(data)
        val runs = mutableListOf<Int>()
        // Start pattern: narrow bar, narrow space, narrow bar, narrow space
        runs.addAll(listOf(1, 1, 1, 1))
        for (i in 0 until digits.length step 2) {
            val d1 = (digits[i] - '0').coerceIn(0, 9)
            val d2 = (digits[i + 1] - '0').coerceIn(0, 9)
            val p1 = itfPatterns[d1]
            val p2 = itfPatterns[d2]
            for (k in 0 until 5) {
                runs.add(if (p1[k] == '2') 2 else 1) // bar
                runs.add(if (p2[k] == '2') 2 else 1) // space
            }
        }
        // Stop pattern: wide bar, narrow space, narrow bar
        runs.addAll(listOf(2, 1, 1))
        return runs
    }

    /**
     * Generuje macierz 2D (true = czarny moduł) dla podglądu QR, Data Matrix oraz PDF417.
     */
    fun build2DMatrix(symbology: BarcodeSymbology, rawValue: String): Array<BooleanArray> {
        val data = rawValue.ifBlank { "KAPIKLUSKA" }
        return when (symbology) {
            BarcodeSymbology.DATA_MATRIX -> buildDataMatrixPreview(data)
            BarcodeSymbology.PDF417 -> buildPdf417Preview(data)
            else -> buildQrPreview(data)
        }
    }

    private fun buildQrPreview(data: String): Array<BooleanArray> {
        val grid = 21
        val matrix = Array(grid) { BooleanArray(grid) }
        fun drawFinder(sr: Int, sc: Int) {
            for (r in 0 until 7) {
                for (c in 0 until 7) {
                    val outer = r == 0 || r == 6 || c == 0 || c == 6
                    val inner = r in 2..4 && c in 2..4
                    matrix[sr + r][sc + c] = outer || inner
                }
            }
        }
        drawFinder(0, 0)
        drawFinder(0, grid - 7)
        drawFinder(grid - 7, 0)

        val seed = data.hashCode()
        for (r in 0 until grid) {
            for (c in 0 until grid) {
                val inFinder = (r < 8 && c < 8) || (r < 8 && c >= grid - 8) || (r >= grid - 8 && c < 8)
                if (!inFinder) {
                    if (r == 6 || c == 6) {
                        matrix[r][c] = (r + c) % 2 == 0
                    } else {
                        val charCode = data[(r * 7 + c) % data.length].code
                        matrix[r][c] = ((seed xor (r * 37 + c * 19) xor charCode) and 1) == 0
                    }
                }
            }
        }
        return matrix
    }

    private fun buildDataMatrixPreview(data: String): Array<BooleanArray> {
        val size = 16
        val matrix = Array(size) { BooleanArray(size) }
        val seed = data.hashCode()
        for (r in 0 until size) {
            for (c in 0 until size) {
                when {
                    c == 0 || r == size - 1 -> matrix[r][c] = true // L-finder solid edge
                    r == 0 -> matrix[r][c] = (c % 2 == 0)         // Top clock track
                    c == size - 1 -> matrix[r][c] = (r % 2 == 1)  // Right clock track
                    else -> {
                        val charCode = data[(r * 11 + c) % data.length].code
                        matrix[r][c] = ((seed xor (r * 29 + c * 43) xor charCode) and 1) == 0
                    }
                }
            }
        }
        return matrix
    }

    private fun buildPdf417Preview(data: String): Array<BooleanArray> {
        val rows = 8
        val cols = 38
        val matrix = Array(rows) { BooleanArray(cols) }
        val startGuard = intArrayOf(1, 1, 1, 1, 0, 1, 0, 1)
        val stopGuard = intArrayOf(1, 1, 0, 1, 0, 1, 1, 1)
        val seed = data.hashCode()
        for (r in 0 until rows) {
            for (c in 0 until startGuard.size) {
                matrix[r][c] = startGuard[c] == 1
                matrix[r][cols - stopGuard.size + c] = stopGuard[c] == 1
            }
            for (c in startGuard.size until (cols - stopGuard.size)) {
                val charCode = data[(r * 13 + c) % data.length].code
                val v = (seed xor (r * 41 + c * 17) xor charCode)
                matrix[r][c] = (v % 3) != 0
            }
        }
        return matrix
    }
}
