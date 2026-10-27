import java.util.Locale

fun normalizeSectorName(raw: String?): String {
    if (raw.isNullOrBlank()) return "BRAK"
    val s = raw.uppercase(Locale.getDefault()).trim()
    if (s.contains("PANTONERO") || s.contains("PATON") || s.contains("PATTON") || s.contains("INCORA")) return "PATON"
    if (s.contains("B25")) return "B25"
    if (s.contains("B10")) return "B10"
    if (s.contains("WC")) return "WC"
    return "BRAK"
}

fun main() {
    println(normalizeSectorName("1234567890 PATON"))
}
