package com.example.service

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.BuildConfig
import com.example.data.AwbValidator
import com.example.data.OcrParsingDebugReport
import com.example.data.TrackingCandidate
import com.example.util.OcrImageEnhancer
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

private const val TAG = "GeminiService"
private const val AI_TIMEOUT_MS = 60_000L

private val VISION_LOGISTICS_PROMPT = """
    Jesteś systemem OCR logistycznego dla magazynu (FedEx, DHL, etykiety kurierskie, manifesty).
    Przeanalizuj dokładnie przesłane zdjęcie etykiety lub dokumentu i zwróć WYŁĄCZNIE poprawny JSON array obiektów.
    Dla każdej wykrytej przesyłki podaj pola:
    - carrier: "FEDEX", "DHL" lub "UNKNOWN"
    - trackingNumber: numer listu przewozowego (DHL = 10 cyfr, FedEx = 12/15/20/22 cyfr)
    - colli: liczba sztuk jako integer (lub null jeśli brak na etykiecie)
    - weightKg: waga w kg jako liczba (lub null jeśli brak)
    - sector: sektor (PATON, B25, B10, WC) lub "BRAK"
    - confidence: pewność ogólna 0.0-1.0
    - trackingConfidence: pewność numeru listu 0.0-1.0
    - colliConfidence: pewność liczby sztuk 0.0-1.0
    - weightConfidence: pewność wagi 0.0-1.0
    - evidence: krótki fragment tekstu z etykiety potwierdzający numer listu
""".trimIndent()

@Serializable
data class GenerateContentRequest(
    val contents: List<Content>,
    val generationConfig: GenerationConfig? = null,
    val tools: List<Tool>? = null,
    val thinkingConfig: ThinkingConfig? = null
)

@Serializable
data class Content(
    val parts: List<Part>,
    val role: String? = "user"
)

@Serializable
data class Part(
    val text: String? = null,
    val inlineData: InlineData? = null
)

@Serializable
data class InlineData(
    val mimeType: String,
    val data: String
)

@Serializable
data class GenerationConfig(
    val responseMimeType: String? = null,
    val responseSchema: JsonObject? = null
)

@Serializable
data class ThinkingConfig(
    val thinkingLevel: String = "HIGH"
)

@Serializable
data class Tool(
    val googleSearch: JsonObject = buildJsonObject {}
)

@Serializable
data class GenerateContentResponse(
    val candidates: List<Candidate>? = null
)

@Serializable
data class Candidate(
    val content: Content? = null
)

interface GeminiApiService {
    @POST("v1beta/models/{model}:generateContent")
    suspend fun generateContent(
        @Path("model") model: String,
        @Header("x-goog-api-key") apiKey: String,
        @Body request: GenerateContentRequest
    ): GenerateContentResponse
}

interface VertexExpressApiService {
    @POST("v1/publishers/google/models/{model}:generateContent")
    suspend fun generateContent(
        @Path("model") model: String,
        @Header("x-goog-api-key") apiKey: String,
        @Body request: GenerateContentRequest
    ): GenerateContentResponse
}

object GeminiClient {
    private const val BASE_URL = "https://generativelanguage.googleapis.com/"
    private const val VERTEX_EXPRESS_BASE_URL = "https://aiplatform.googleapis.com/"

    private val jsonFormat = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
        explicitNulls = false
    }

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    val service: GeminiApiService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(jsonFormat.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(GeminiApiService::class.java)
    }

    val vertexExpressService: VertexExpressApiService by lazy {
        Retrofit.Builder()
            .baseUrl(VERTEX_EXPRESS_BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(jsonFormat.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(VertexExpressApiService::class.java)
    }
}

private object FirebaseGeminiModels {
    private val packageItemSchema: Schema = Schema.obj(
        properties = mapOf(
            "carrier" to Schema.string("FEDEX, DHL lub UNKNOWN"),
            "trackingNumber" to Schema.string("Numer listu przewozowego"),
            "colli" to Schema.integer("Liczba paczek"),
            "weightKg" to Schema.double("Waga w kg"),
            "sector" to Schema.string("Sektor (PATON, B25, B10, WC) lub BRAK"),
            "confidence" to Schema.double("Pewność ogólna 0..1"),
            "trackingConfidence" to Schema.double("Pewność numeru AWB 0..1"),
            "colliConfidence" to Schema.double("Pewność colli 0..1"),
            "weightConfidence" to Schema.double("Pewność wagi 0..1"),
            "evidence" to Schema.string("Krótki cytat potwierdzający numer listu")
        )
    )

    val flashModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(modelName = "gemini-3.8-flash")
    }

    val flashLiteModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(modelName = "gemini-3.5-flash-lite")
    }

    val visionStructuredModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = Schema.array(packageItemSchema)
            }
        )
    }
}

data class ImageAnalysisResult(
    val items: List<Map<String, String>>,
    val debugReport: OcrParsingDebugReport? = null
)

fun cleanGeminiKey(raw: String): String {
    var k = raw.trim().removeSurrounding("\"").removeSurrounding("'")
    if (k.startsWith("MY_")) {
        k = k.substring(3).trim()
    }
    return k.filterNot { it.isWhitespace() }
}

fun isPlaceholderKey(k: String): Boolean {
    val upper = k.trim().uppercase(Locale.getDefault())
    return upper.isEmpty() ||
        upper == "YOUR_GEMINI_API_KEY" ||
        upper == "MY_GEMINI_API_KEY" ||
        upper.startsWith("YOUR_") ||
        upper.startsWith("PLACEHOLDER")
}

fun getEffectiveApiKey(customApiKey: String = ""): String {
    val trimmed = cleanGeminiKey(customApiKey)
    if (trimmed.isNotBlank() && !isPlaceholderKey(trimmed)) {
        return trimmed
    }
    val configKey = try {
        cleanGeminiKey(BuildConfig.GEMINI_API_KEY)
    } catch (_: Throwable) {
        ""
    }
    if (configKey.isNotBlank() && !isPlaceholderKey(configKey)) {
        return configKey
    }
    return ""
}

fun Bitmap.toBase64(): String {
    val baos = ByteArrayOutputStream()
    this.compress(Bitmap.CompressFormat.JPEG, 85, baos)
    return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
}

fun scaleBitmapForOcr(source: Bitmap, maxEdge: Int = 1600): Bitmap {
    val w = source.width
    val h = source.height
    if (w <= maxEdge && h <= maxEdge) return source
    val scale = maxEdge.toFloat() / maxOf(w, h).toFloat()
    val newW = (w * scale).toInt().coerceAtLeast(1)
    val newH = (h * scale).toInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(source, newW, newH, true)
}

private suspend fun generateWithConfiguredKey(
    model: String,
    apiKey: String,
    request: GenerateContentRequest
): Pair<GenerateContentResponse, String> {
    return if (apiKey.startsWith("AQ.")) {
        val resp = GeminiClient.vertexExpressService.generateContent(model, apiKey, request)
        resp to "GEMINI VERTEX EXPRESS"
    } else {
        val resp = GeminiClient.service.generateContent(model, apiKey, request)
        resp to "GEMINI API"
    }
}

private fun extractGoogleErrorMessage(e: HttpException): String {
    val code = e.code()
    val rawBody = runCatching { e.response()?.errorBody()?.string() }.getOrNull().orEmpty()
    val parsedMsg = runCatching {
        val err = JSONObject(rawBody).optJSONObject("error")
        val msg = err?.optString("message").orEmpty()
        val status = err?.optString("status").orEmpty()
        when {
            msg.isNotBlank() && status.isNotBlank() -> "$status: $msg"
            msg.isNotBlank() -> msg
            else -> rawBody.take(180)
        }
    }.getOrDefault(rawBody.take(180))
    return "HTTP $code ($parsedMsg): "
}

suspend fun testGeminiApiKey(customApiKey: String = ""): Pair<Boolean, String> = withContext(Dispatchers.IO) {
    val effectiveKey = getEffectiveApiKey(customApiKey)
    var lastKeyError = ""
    if (effectiveKey.isNotBlank()) {
        val req = GenerateContentRequest(
            contents = listOf(Content(parts = listOf(Part(text = "Odpowiedz krótko: OK"))))
        )
        for (model in listOf("gemini-3.8-flash", "gemini-3.5-flash-lite")) {
            try {
                val (resp, backendLabel) = withTimeout(AI_TIMEOUT_MS) {
                    generateWithConfiguredKey(model, effectiveKey, req)
                }
                val txt = resp.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text?.trim().orEmpty()
                if (txt.isNotBlank()) {
                    return@withContext true to "$backendLabel OK (Model: $model, Odpowiedź: ${txt.take(40)})"
                }
            } catch (e: HttpException) {
                lastKeyError = extractGoogleErrorMessage(e)
                Log.e(TAG, "Configured Gemini key test failed for model=$model", e)
            } catch (_: kotlinx.coroutines.TimeoutCancellationException) {
                lastKeyError = "Przekroczono limit czasu (60s)"
            } catch (e: Exception) {
                lastKeyError = e.localizedMessage ?: e.message ?: "Błąd sieci"
                Log.e(TAG, "Configured Gemini key test failed for model=$model", e)
            }
        }
    }

    try {
        val fbResp = withTimeout(AI_TIMEOUT_MS) {
            FirebaseGeminiModels.flashModel.generateContent("Odpowiedz krótko: OK")
        }
        val fbText = fbResp.text?.trim().orEmpty()
        if (fbText.isNotBlank()) {
            val msg = if (lastKeyError.isNotBlank()) {
                "FIREBASE AI LOGIC OK (gemini-3.8-flash — aktywne połączenie rezerwowe, odpowiedź: ${fbText.take(30)}; klucz: $lastKeyError)"
            } else {
                "FIREBASE AI LOGIC OK (gemini-3.8-flash, odpowiedź: ${fbText.take(30)})"
            }
            return@withContext true to msg
        }
        val extra = if (lastKeyError.isNotBlank()) " Ostatni komunikat klucza: $lastKeyError" else ""
        false to "Firebase AI Logic zwróciło pustą odpowiedź.$extra"
    } catch (_: kotlinx.coroutines.TimeoutCancellationException) {
        Log.e(TAG, "Firebase AI Logic test timed out")
        false to "Przekroczono limit czasu połączenia z Gemini 3.8 (60s)."
    } catch (e: Exception) {
        Log.e(TAG, "Firebase AI Logic test failed", e)
        val detail = e.localizedMessage ?: e.message ?: "sprawdź połączenie"
        val suffix = if (lastKeyError.isNotBlank()) " | REST: $lastKeyError" else ""
        false to "Błąd Gemini 3.8 / Firebase AI Logic: $detail$suffix"
    }
}

suspend fun analyzePackageImage(
    bitmap: Bitmap,
    customApiKey: String = "",
    openAiKey: String = "",
    allowOpenAiVisionFallback: Boolean = false
): List<Map<String, String>> = analyzePackageImageWithDebug(
    bitmap = bitmap,
    customApiKey = customApiKey,
    openAiKey = openAiKey,
    allowOpenAiVisionFallback = allowOpenAiVisionFallback
).items

suspend fun analyzePackageImageWithDebug(
    bitmap: Bitmap,
    customApiKey: String = "",
    openAiKey: String = "",
    allowOpenAiVisionFallback: Boolean = false
): ImageAnalysisResult = withContext(Dispatchers.IO) {
    val prepared = OcrImageEnhancer.enhanceForOcr(scaleBitmapForOcr(bitmap, 1600))
    val localText = recognizeLocalMlKitText(prepared)
    val localReport = if (localText.isNotBlank()) {
        AwbValidator.parseDocumentCandidatesWithDebug(localText, "OCZEKIWANIE")
    } else null

    val localCandidates = localReport?.candidates.orEmpty()
    val effectiveKey = getEffectiveApiKey(customApiKey)
    var visionRawText = ""

    if (effectiveKey.isNotBlank()) {
        val base64 = prepared.toBase64()
        val request = GenerateContentRequest(
            contents = listOf(
                Content(
                    parts = listOf(
                        Part(text = VISION_LOGISTICS_PROMPT),
                        Part(inlineData = InlineData(mimeType = "image/jpeg", data = base64))
                    )
                )
            ),
            generationConfig = GenerationConfig(responseMimeType = "application/json")
        )
        for (model in listOf("gemini-3.8-flash", "gemini-3.5-flash-lite")) {
            try {
                val (resp, _) = withTimeout(AI_TIMEOUT_MS) {
                    generateWithConfiguredKey(model, effectiveKey, request)
                }
                val candidateText = resp.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text.orEmpty()
                if (candidateText.isNotBlank()) {
                    visionRawText = candidateText
                    break
                }
            } catch (_: kotlinx.coroutines.TimeoutCancellationException) {
                Log.w(TAG, "Configured API key vision timed out")
            } catch (e: Exception) {
                Log.w(TAG, "Configured API key vision failed for model=$model", e)
            }
        }
    }

    if (visionRawText.isBlank()) {
        try {
            val fbResp = withTimeout(AI_TIMEOUT_MS) {
                FirebaseGeminiModels.visionStructuredModel.generateContent(
                    content {
                        image(prepared)
                        text(VISION_LOGISTICS_PROMPT)
                    }
                )
            }
            visionRawText = fbResp.text.orEmpty()
        } catch (_: kotlinx.coroutines.TimeoutCancellationException) {
            Log.w(TAG, "Firebase AI Logic vision timed out")
        } catch (e: Exception) {
            Log.w(TAG, "Firebase AI Logic vision failed", e)
        }
    }

    val visionItems = if (visionRawText.isNotBlank()) {
        parseVisionJsonItems(visionRawText, localCandidates)
    } else emptyList()

    if (visionItems.isNotEmpty()) {
        return@withContext ImageAnalysisResult(items = visionItems, debugReport = localReport)
    }

    if (allowOpenAiVisionFallback && OpenAiService.getEffectiveOpenAiKey(openAiKey).isNotBlank()) {
        try {
            val openAiItems = OpenAiService.analyzePackageImageWithOpenAi(prepared, openAiKey)
            if (openAiItems.isNotEmpty()) {
                Log.i(TAG, "Dual-AI Collaboration: OpenAI Vision processed ${openAiItems.size} entries")
                return@withContext ImageAnalysisResult(items = openAiItems, debugReport = localReport)
            }
        } catch (e: Exception) {
            Log.w(TAG, "OpenAI fallback failed", e)
        }
    }

    val localEntries = localReport?.parsedEntries.orEmpty()
    val fallbackItems = localEntries.map { entry ->
        val cleanAwb = AwbValidator.cleanAwb(entry.awb)
        val validation = AwbValidator.validateAwbCarrier(cleanAwb)
        val carrier = validation.carrier ?: "UNKNOWN"
        val scoreInt = (entry.confidence * 100.0).toInt().coerceIn(0, 100)
        Log.d(
            "AwbDataFlow",
            "Local OCR Fallback -> AWB: $cleanAwb (src: ${entry.awbSource}), COLLI: ${entry.colli}, WEIGHT: ${entry.weight})"
        )
        mapOf(
            "awb" to cleanAwb,
            "colli" to if (entry.colli > 0) entry.colli.toString() else "",
            "weight" to if (entry.weight > 0.0) entry.weight.toString() else "",
            "sector" to entry.dest.ifBlank { "BRAK" },
            "status" to if (validation.valid && entry.confidence >= 0.50) "OCZEKIWANIE" else "WYMAGA POTWIERDZENIA",
            "carrier" to carrier,
            "confidence" to String.format(Locale.US, "%.2f", entry.confidence),
            "score" to scoreInt.toString(),
            "awbSource" to entry.awbSource.ifBlank { "OCR" },
            "colliSource" to entry.colliSource.ifBlank { "NONE" },
            "weightSource" to entry.weightSource.ifBlank { "NONE" }
        )
    }
    ImageAnalysisResult(items = fallbackItems, debugReport = localReport)
}

private suspend fun recognizeLocalMlKitText(bitmap: Bitmap): String = suspendCancellableCoroutine { cont ->
    try {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val image = InputImage.fromBitmap(bitmap, 0)
        recognizer.process(image)
            .addOnSuccessListener { visionText ->
                if (cont.isActive) cont.resume(visionText.text.orEmpty())
            }
            .addOnFailureListener { e ->
                Log.w(TAG, "Local MLKit OCR failed", e)
                if (cont.isActive) cont.resume("")
            }
    } catch (e: Exception) {
        Log.w(TAG, "Local MLKit OCR failed", e)
        if (cont.isActive) cont.resume("")
    }
}

private fun parseVisionJsonItems(
    rawText: String,
    localCandidates: List<TrackingCandidate>
): List<Map<String, String>> {
    val clean = rawText.replace(Regex("```json\\n?"), "").replace("```", "").trim()
    if (clean.isBlank()) return emptyList()

    val array = try {
        JSONArray(clean)
    } catch (_: Exception) {
        try {
            JSONArray().put(JSONObject(clean))
        } catch (_: Exception) {
            return emptyList()
        }
    }

    val results = mutableListOf<Map<String, String>>()
    for (i in 0 until array.length()) {
        val obj = array.optJSONObject(i) ?: continue
        val rawAwb = obj.optString("trackingNumber", obj.optString("awb", "")).trim()
        val cleanAwb = AwbValidator.cleanAwb(rawAwb)
        if (cleanAwb.isBlank()) continue

        val validation = AwbValidator.validateAwbCarrier(cleanAwb)
        val rawCarrier = obj.optString("carrier", "").trim().uppercase(Locale.getDefault())
        val carrier = when {
            rawCarrier == "DHL" || rawCarrier == "FEDEX" -> rawCarrier
            !validation.carrier.isNullOrBlank() -> validation.carrier
            cleanAwb.length == 10 -> "DHL"
            else -> "UNKNOWN"
        }

        val rawConf = obj.optDouble("trackingConfidence", Double.NaN).takeIf { !it.isNaN() }
            ?: obj.optDouble("confidence", Double.NaN).takeIf { !it.isNaN() }
            ?: 0.65
        var effConf = rawConf.coerceIn(0.0, 1.0)
        val matchingLocal = localCandidates.find { it.trackingNumber == cleanAwb }
        if (matchingLocal != null) {
            effConf = maxOf(effConf, matchingLocal.confidence)
        }
        if (!validation.valid) effConf = minOf(effConf, 0.45)

        val colliStr = if (!obj.isNull("colli")) {
            obj.optInt("colli", 0).takeIf { it > 0 }?.toString().orEmpty()
        } else ""
        val weightStr = if (!obj.isNull("weightKg") || !obj.isNull("weight")) {
            val w = if (!obj.isNull("weightKg")) obj.optDouble("weightKg", 0.0) else obj.optDouble("weight", 0.0)
            w.takeIf { !it.isNaN() && it > 0.0 }?.toString().orEmpty()
        } else ""
        val sector = AwbValidator.normalizeSectorName(obj.optString("sector", "BRAK")).ifBlank { "BRAK" }
        val evidence = obj.optString("evidence", "").trim()
        val scoreInt = (effConf * 100.0).toInt().coerceIn(0, 100)

        val candidate = TrackingCandidate(
            carrier = carrier,
            trackingNumber = cleanAwb,
            confidence = effConf,
            score = scoreInt,
            source = "VISION",
            context = evidence.ifBlank { null },
            isValid = validation.valid && effConf >= 0.50
        )
        val validCandidate = AwbValidator.validateTrackingCandidate(candidate)
        val statusVal = if (validCandidate && validation.valid && effConf >= 0.50) {
            "OCZEKIWANIE"
        } else {
            "WYMAGA POTWIERDZENIA"
        }
        val rejection = if (statusVal == "OCZEKIWANIE") "" else "Wymaga weryfikacji operatora (niski wskaźnik dopasowania)"

        val awbSource = if (matchingLocal != null) "OCR+GEMINI" else "GEMINI"
        val colliSource = if (colliStr.isNotBlank()) "GEMINI" else "NONE"
        val weightSource = if (weightStr.isNotBlank()) "GEMINI" else "NONE"

        Log.d(
            "AwbDataFlow",
            "Gemini Pipeline -> AWB: $cleanAwb (src: $awbSource), CARRIER: $carrier, COLLI: $colliStr, WEIGHT: $weightStr, STATUS: $statusVal"
        )

        results.add(
            mapOf(
                "awb" to cleanAwb,
                "colli" to colliStr,
                "weight" to weightStr,
                "sector" to sector,
                "status" to statusVal,
                "carrier" to carrier,
                "confidence" to String.format(Locale.US, "%.2f", effConf),
                "score" to scoreInt.toString(),
                "awbSource" to awbSource,
                "colliSource" to colliSource,
                "weightSource" to weightSource,
                "rejectionReason" to rejection
            )
        )
    }
    return results
}

suspend fun deepAnalyzeWithHighThinking(
    prompt: String,
    customApiKey: String = ""
): String = withContext(Dispatchers.IO) {
    val effectiveKey = getEffectiveApiKey(customApiKey)
    if (effectiveKey.isNotBlank()) {
        val req = GenerateContentRequest(
            contents = listOf(Content(parts = listOf(Part(text = prompt)))),
            thinkingConfig = ThinkingConfig("HIGH")
        )
        for (model in listOf("gemini-3.8-flash", "gemini-3.5-flash-lite")) {
            try {
                val (resp, _) = generateWithConfiguredKey(model, effectiveKey, req)
                val txt = resp.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text.orEmpty()
                if (txt.isNotBlank()) return@withContext txt
            } catch (e: Exception) {
                Log.e(TAG, "deepAnalyzeWithHighThinking custom key failed", e)
            }
        }
    }

    try {
        val fbResp = withTimeout(AI_TIMEOUT_MS) {
            FirebaseGeminiModels.flashModel.generateContent(prompt)
        }
        fbResp.text?.takeIf { it.isNotBlank() } ?: "Model zwrócił pustą odpowiedź."
    } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
        Log.e(TAG, "deepAnalyzeWithHighThinking timed out", e)
        "Przekroczono limit czasu głębokiej analizy (60s)."
    } catch (e: Exception) {
        Log.e(TAG, "deepAnalyzeWithHighThinking failed", e)
        "Błąd analizy AI: ${e.localizedMessage ?: "spróbuj ponownie."}"
    }
}

suspend fun fastClassifyText(
    prompt: String,
    customApiKey: String = ""
): String = withContext(Dispatchers.IO) {
    val effectiveKey = getEffectiveApiKey(customApiKey)
    if (effectiveKey.isNotBlank()) {
        val req = GenerateContentRequest(
            contents = listOf(Content(parts = listOf(Part(text = prompt))))
        )
        for (model in listOf("gemini-3.5-flash-lite", "gemini-3.8-flash")) {
            try {
                val (resp, _) = generateWithConfiguredKey(model, effectiveKey, req)
                val txt = resp.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text.orEmpty()
                if (txt.isNotBlank()) return@withContext txt
            } catch (_: Exception) {
            }
        }
    }
    try {
        val fbResp = withTimeout(AI_TIMEOUT_MS) {
            FirebaseGeminiModels.flashLiteModel.generateContent(prompt)
        }
        fbResp.text.orEmpty()
    } catch (_: Exception) {
        ""
    }
}

suspend fun queryWithSearchGrounding(
    prompt: String,
    customApiKey: String = ""
): String = withContext(Dispatchers.IO) {
    val effectiveKey = getEffectiveApiKey(customApiKey)
    if (effectiveKey.isNotBlank()) {
        val req = GenerateContentRequest(
            contents = listOf(Content(parts = listOf(Part(text = prompt)))),
            tools = listOf(Tool())
        )
        for (model in listOf("gemini-3.8-flash", "gemini-3.5-flash-lite")) {
            try {
                val (resp, _) = generateWithConfiguredKey(model, effectiveKey, req)
                val txt = resp.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text.orEmpty()
                if (txt.isNotBlank()) return@withContext txt
            } catch (_: Exception) {
            }
        }
    }
    try {
        val fbResp = withTimeout(AI_TIMEOUT_MS) {
            FirebaseGeminiModels.flashModel.generateContent(prompt)
        }
        fbResp.text.orEmpty()
    } catch (_: Exception) {
        ""
    }
}
