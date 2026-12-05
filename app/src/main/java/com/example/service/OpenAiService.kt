package com.example.service

import com.example.BuildConfig
import com.example.data.AwbValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

fun isPlaceholderKey(key: String?): Boolean {
    val clean = key?.trim().orEmpty()
    if (clean.isEmpty()) return true
    val lower = clean.lowercase(Locale.ROOT)
    return lower.contains("placeholder") ||
        lower.contains("your_api_key") ||
        lower.contains("your_gemini_api_key") ||
        lower.contains("your_openai_api_key") ||
        lower.contains("changeme") ||
        lower.contains("todo") ||
        lower == "null" ||
        lower == "brak"
}

fun cleanGeminiKey(raw: String?): String {
    var trimmed = raw?.trim().orEmpty()
    if (trimmed.startsWith("Bearer ", ignoreCase = true)) {
        trimmed = trimmed.substring(7).trim()
    }
    trimmed = trimmed.trim('\'', '"', ' ', '\n', '\r', '\t')
    return trimmed
}

fun getEffectiveApiKey(customKey: String? = null): String {
    val cleanedCustom = cleanGeminiKey(customKey)
    if (cleanedCustom.isNotBlank() && !isPlaceholderKey(cleanedCustom)) {
        return cleanedCustom
    }
    val buildKey = cleanGeminiKey(BuildConfig.GEMINI_API_KEY)
    if (buildKey.isNotBlank() && !isPlaceholderKey(buildKey)) {
        return buildKey
    }
    return ""
}

suspend fun testGeminiApiKey(key: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
    val cleaned = cleanGeminiKey(key)
    if (cleaned.isBlank() || isPlaceholderKey(cleaned)) {
        return@withContext Pair(false, "Wprowadź prawidłowy klucz Gemini API")
    }
    if (cleaned.length < 16) {
        return@withContext Pair(false, "Klucz Gemini API jest za krótki")
    }
    return@withContext runCatching {
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models?key=$cleaned")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 5000
            readTimeout = 5000
        }
        val code = conn.responseCode
        conn.disconnect()
        if (code in 200..299) {
            Pair(true, "Klucz Gemini API zweryfikowany (HTTP $code)")
        } else {
            Pair(false, "Błąd weryfikacji klucza Gemini API (HTTP $code)")
        }
    }.getOrElse { err ->
        Pair(false, "Brak połączenia z API Gemini: ${err.localizedMessage ?: "timeout"}")
    }
}

suspend fun testOpenAiApiKey(key: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
    val cleaned = cleanGeminiKey(key)
    if (cleaned.isBlank() || OpenAiService.isPlaceholderKey(cleaned)) {
        return@withContext Pair(false, "Wprowadź prawidłowy klucz OpenAI API")
    }
    return@withContext runCatching {
        val url = URL("https://api.openai.com/v1/models")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("Authorization", "Bearer $cleaned")
            connectTimeout = 5000
            readTimeout = 5000
        }
        val code = conn.responseCode
        conn.disconnect()
        if (code in 200..299) {
            Pair(true, "Klucz OpenAI API zweryfikowany (HTTP $code)")
        } else {
            Pair(false, "Błąd weryfikacji klucza OpenAI API (HTTP $code)")
        }
    }.getOrElse { err ->
        Pair(false, "Brak połączenia z API OpenAI: ${err.localizedMessage ?: "timeout"}")
    }
}

object OpenAiService {

    fun isPlaceholderKey(key: String?): Boolean {
        val clean = key?.trim().orEmpty()
        if (clean.isEmpty()) return true
        val lower = clean.lowercase(Locale.ROOT)
        return lower.contains("placeholder") ||
            lower.contains("your_openai") ||
            lower.contains("your_api_key") ||
            lower.contains("todo") ||
            lower.contains("changeme") ||
            lower == "null"
    }

    fun parseVisionResponse(rawJson: String): List<Map<String, String>> {
        val stripped = rawJson.trim()
            .removePrefix("```json")
            .removePrefix("```JSON")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        if (stripped.isBlank()) return emptyList()

        val jsonArray: JSONArray = when {
            stripped.startsWith("[") -> runCatching { JSONArray(stripped) }.getOrNull() ?: return emptyList()
            stripped.startsWith("{") -> {
                val obj = runCatching { JSONObject(stripped) }.getOrNull() ?: return emptyList()
                obj.optJSONArray("packages")
                    ?: obj.optJSONArray("items")
                    ?: JSONArray().apply { put(obj) }
            }
            else -> {
                val startIdx = stripped.indexOf('[')
                val endIdx = stripped.lastIndexOf(']')
                if (startIdx >= 0 && endIdx > startIdx) {
                    runCatching { JSONArray(stripped.substring(startIdx, endIdx + 1)) }.getOrNull() ?: return emptyList()
                } else {
                    return emptyList()
                }
            }
        }

        val out = mutableListOf<Map<String, String>>()
        for (i in 0 until jsonArray.length()) {
            val obj = jsonArray.optJSONObject(i) ?: continue
            val rawTracking = obj.optString("trackingNumber")
                .ifBlank { obj.optString("awb") }
                .trim()
            val cleanAwb = AwbValidator.cleanAwb(rawTracking).ifBlank { rawTracking }
            if (cleanAwb.isBlank()) continue

            val rawCarrier = obj.optString("carrier").trim().uppercase(Locale.ROOT)
            val carrierCheck = AwbValidator.validateAwbCarrier(cleanAwb)
            val effectiveCarrier = if (rawCarrier.isNotBlank() && rawCarrier != "UNKNOWN") {
                rawCarrier
            } else {
                carrierCheck.carrier ?: "UNKNOWN"
            }

            val confRaw: Double? = when {
                obj.has("trackingConfidence") && !obj.isNull("trackingConfidence") ->
                    obj.optDouble("trackingConfidence", Double.NaN).takeIf { it.isFinite() }
                obj.has("confidence") && !obj.isNull("confidence") ->
                    obj.optDouble("confidence", Double.NaN).takeIf { it.isFinite() }
                else -> null
            }
            val effectiveConf = (confRaw ?: 0.55).coerceIn(0.0, 1.0)
            val scoreInt = (effectiveConf * 100.0).toInt().coerceIn(0, 100)
            val confFormatted = String.format(Locale.US, "%.2f", effectiveConf)

            val formatValid = carrierCheck.valid && (effectiveCarrier != "UNKNOWN")
            val needsReview = !formatValid || effectiveConf < 0.50

            val reason = when {
                !carrierCheck.valid ->
                    "Wymaga weryfikacji operatora: nieprawidłowa długość/format numeru (${cleanAwb.length} zn.)"
                effectiveCarrier == "UNKNOWN" ->
                    "Wymaga weryfikacji operatora: nierozpoznany przewoźnik"
                effectiveConf < 0.50 ->
                    "Wymaga weryfikacji operatora: niska pewność OCR ($scoreInt%)"
                else -> obj.optString("rejectionReason", "")
            }

            val colliVal = obj.optInt("colli", 1).coerceAtLeast(1)
            val weightVal = if (obj.has("weightKg") && !obj.isNull("weightKg")) {
                obj.optDouble("weightKg", 0.0)
            } else {
                obj.optDouble("weight", 0.0)
            }
            val sectorRaw = obj.optString("sector").ifBlank { obj.optString("dest") }
            val normalizedSector = if (sectorRaw.isBlank()) "BRAK" else AwbValidator.normalizeSectorName(sectorRaw)

            val map = linkedMapOf(
                "awb" to cleanAwb,
                "carrier" to effectiveCarrier,
                "colli" to colliVal.toString(),
                "weight" to if (weightVal > 0.0) String.format(Locale.US, "%.2f", weightVal) else "",
                "sector" to normalizedSector,
                "confidence" to confFormatted,
                "score" to scoreInt.toString(),
                "status" to if (needsReview) "WYMAGA POTWIERDZENIA" else "OCZEKIWANIE",
                "awbSource" to "OPENAI_VISION",
                "evidence" to obj.optString("evidence", ""),
                "rejectionReason" to reason
            )
            out.add(map)
        }
        return out
    }

    suspend fun analyzeImageBase64(
        base64Jpeg: String,
        apiKey: String,
        model: String = "gpt-4o"
    ): Result<List<Map<String, String>>> = withContext(Dispatchers.IO) {
        val cleanedKey = cleanGeminiKey(apiKey)
        if (cleanedKey.isBlank() || isPlaceholderKey(cleanedKey)) {
            return@withContext Result.failure(IllegalStateException("Brak poprawnego klucza OpenAI API"))
        }
        runCatching {
            val payload = JSONObject().apply {
                put("model", model.ifBlank { "gpt-4o" })
                put("temperature", 0.1)
                put("messages", JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", JSONArray().apply {
                            put(JSONObject().apply {
                                put("type", "text")
                                put(
                                    "text",
                                    "Extract all shipping labels/AWB tracking numbers (DHL 10-digit, FedEx 12-15 digits), colli count, weightKg, and destination sector. Return strictly a JSON array of objects with keys: carrier, trackingNumber, colli, weightKg, sector, confidence (0.0-1.0), evidence."
                                )
                            })
                            put(JSONObject().apply {
                                put("type", "image_url")
                                put("image_url", JSONObject().apply {
                                    put("url", "data:image/jpeg;base64,$base64Jpeg")
                                })
                            })
                        })
                    })
                })
            }

            val url = URL("https://api.openai.com/v1/chat/completions")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 20000
                readTimeout = 30000
                setRequestProperty("Authorization", "Bearer $cleanedKey")
                setRequestProperty("Content-Type", "application/json")
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText() }.orEmpty()
            conn.disconnect()
            if (code !in 200..299) {
                throw IllegalStateException("OpenAI Vision HTTP $code: $body")
            }
            val root = JSONObject(body)
            val content = root.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                .orEmpty()
            parseVisionResponse(content)
        }
    }
}
