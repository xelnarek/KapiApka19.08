package com.example.service

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.BuildConfig
import com.example.data.AwbValidator
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Path
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

private const val TAG = "GeminiService"
private const val AI_TIMEOUT_MS = 60_000L

@Serializable
data class GenerateContentRequest(
    val contents: List<Content>,
    val generationConfig: GenerationConfig? = null,
    val tools: List<Tool>? = null,
    val thinkingConfig: ThinkingConfig? = null
)

@Serializable
data class ThinkingConfig(
    val thinkingLevel: String = "HIGH"
)

@Serializable
data class Tool(
    val googleSearch: JsonObject? = JsonObject(emptyMap())
)

@Serializable
data class Content(
    val parts: List<Part>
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
data class GenerateContentResponse(
    val candidates: List<Candidate>? = null
)

@Serializable
data class Candidate(
    val content: Content
)

interface GeminiApiService {
    @POST("v1beta/models/{model}:generateContent")
    suspend fun generateContent(
        @Path("model") model: String,
        @retrofit2.http.Header("x-goog-api-key") apiKey: String,
        @Body request: GenerateContentRequest
    ): GenerateContentResponse
}

interface VertexExpressApiService {
    @POST("v1/publishers/google/models/{model}:generateContent")
    suspend fun generateContent(
        @Path("model") model: String,
        @retrofit2.http.Header("x-goog-api-key") apiKey: String,
        @Body request: GenerateContentRequest
    ): GenerateContentResponse
}

object GeminiClient {
    private const val BASE_URL = "https://generativelanguage.googleapis.com/"
    private const val VERTEX_EXPRESS_BASE_URL = "https://aiplatform.googleapis.com/"

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonFormat = Json { ignoreUnknownKeys = true }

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

private suspend fun generateWithConfiguredKey(
    apiKey: String,
    model: String,
    request: GenerateContentRequest
): Pair<GenerateContentResponse, String> {
    return try {
        val response = withTimeout(AI_TIMEOUT_MS) {
            GeminiClient.service.generateContent(
                model = model,
                apiKey = apiKey,
                request = request
            )
        }
        response to "GEMINI API"
    } catch (e: retrofit2.HttpException) {
        if (apiKey.startsWith("AQ.", ignoreCase = true) && e.code() in setOf(400, 401, 403, 404)) {
            val vertexResponse = withTimeout(AI_TIMEOUT_MS) {
                GeminiClient.vertexExpressService.generateContent(
                    model = model,
                    apiKey = apiKey,
                    request = request
                )
            }
            vertexResponse to "GEMINI VERTEX EXPRESS"
        } else {
            throw e
        }
    }
}

private object FirebaseGeminiModels {
    private val packageItemSchema = Schema.obj(
        properties = mapOf(
            "carrier" to Schema.string(description = "FEDEX, DHL lub UNKNOWN"),
            "trackingNumber" to Schema.string(description = "Numer AWB / TRK#", nullable = true),
            "colli" to Schema.integer(description = "Liczba paczek / colli", nullable = true),
            "weightKg" to Schema.double(description = "Waga w kilogramach (KG)", nullable = true),
            "confidence" to Schema.double(description = "Ogólna pewność 0.0..1.0"),
            "trackingConfidence" to Schema.double(description = "Pewność numeru listu 0.0..1.0", nullable = true),
            "colliConfidence" to Schema.double(description = "Pewność ilości sztuk 0.0..1.0", nullable = true),
            "weightConfidence" to Schema.double(description = "Pewność wagi 0.0..1.0", nullable = true),
            "sector" to Schema.string(description = "Sektor magazynu lub BRAK"),
            "evidence" to Schema.string(description = "Fragment etykiety potwierdzający odczyt", nullable = true)
        ),
        optionalProperties = listOf(
            "trackingNumber",
            "colli",
            "weightKg",
            "trackingConfidence",
            "colliConfidence",
            "weightConfidence",
            "evidence"
        )
    )

    val flashModel by lazy {
        Firebase.ai.generativeModel("gemini-3.8-flash")
    }

    val flashLiteModel by lazy {
        Firebase.ai.generativeModel("gemini-3.5-flash-lite")
    }

    val visionStructuredModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = Schema.array(packageItemSchema)
            }
        )
    }
}

fun Bitmap.toBase64(): String {
    val maxDimension = 1600
    val scaledBitmap = if (width > maxDimension || height > maxDimension) {
        val ratio = width.toFloat() / height.toFloat()
        val (newWidth, newHeight) = if (ratio > 1f) {
            Pair(maxDimension, (maxDimension / ratio).toInt().coerceAtLeast(1))
        } else {
            Pair((maxDimension * ratio).toInt().coerceAtLeast(1), maxDimension)
        }
        Bitmap.createScaledBitmap(this, newWidth, newHeight, true)
    } else {
        this
    }

    val outputStream = ByteArrayOutputStream()
    scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 88, outputStream)

    if (scaledBitmap != this && !scaledBitmap.isRecycled) {
        scaledBitmap.recycle()
    }

    return Base64.encodeToString(outputStream.toByteArray(), Base64.NO_WRAP)
}

fun scaleBitmapForOcr(source: Bitmap, maxDim: Int = 1600): Bitmap {
    if (source.width <= maxDim && source.height <= maxDim) {
        return source
    }
    val ratio = source.width.toFloat() / source.height.toFloat()
    val (newWidth, newHeight) = if (ratio > 1f) {
        Pair(maxDim, (maxDim / ratio).toInt().coerceAtLeast(1))
    } else {
        Pair((maxDim * ratio).toInt().coerceAtLeast(1), maxDim)
    }
    return Bitmap.createScaledBitmap(source, newWidth, newHeight, true)
}

fun cleanGeminiKey(raw: String): String {
    var k = raw.trim().removeSurrounding("\"").removeSurrounding("'")
    if (k.startsWith("Bearer ", ignoreCase = true)) {
        k = k.substring(7).trim()
    }
    if (k.startsWith("MY_")) {
        k = k.substring(3).trim()
    }
    return k.filterNot { it.isWhitespace() }
}

fun isPlaceholderKey(k: String): Boolean {
    val upper = k.trim().uppercase()
    return upper.isEmpty() || upper == "YOUR_GEMINI_API_KEY" || upper == "MY_GEMINI_API_KEY" || upper.startsWith("YOUR_") || upper.startsWith("PLACEHOLDER")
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

private fun extractGoogleErrorMessage(e: retrofit2.HttpException): String {
    val code = e.code()
    val rawBody = try { e.response()?.errorBody()?.string() } catch (_: Exception) { null }
    if (!rawBody.isNullOrBlank()) {
        try {
            val json = Json.parseToJsonElement(rawBody).jsonObject
            val errorObj = json["error"]?.jsonObject
            val msg = errorObj?.get("message")?.jsonPrimitive?.contentOrNull
            val status = errorObj?.get("status")?.jsonPrimitive?.contentOrNull
            if (!msg.isNullOrBlank()) {
                return "HTTP $code ($status): $msg"
            }
        } catch (_: Exception) {
            return "HTTP $code: $rawBody"
        }
    }
    return "HTTP $code: ${e.message()}"
}

private fun parseVisionJsonItems(
    rawJsonText: String,
    localOcrEntries: List<com.example.data.ParsedPackageEntry>
): List<Map<String, String>> {
    val jsonElement = Json.parseToJsonElement(rawJsonText.trim())
    val jsonArray = if (jsonElement is JsonArray) jsonElement else buildJsonArray { add(jsonElement) }

    return jsonArray.mapNotNull { element ->
        val obj = element.jsonObject
        val rawAwb = obj["trackingNumber"]?.jsonPrimitive?.contentOrNull?.trim()
            ?: obj["awb"]?.jsonPrimitive?.contentOrNull?.trim() ?: ""
        val cleanAwb = AwbValidator.cleanAwb(rawAwb)
        if (cleanAwb.isBlank()) return@mapNotNull null

        val carrierDetected = obj["carrier"]?.jsonPrimitive?.contentOrNull?.trim()?.uppercase()
            ?: if (cleanAwb.length == 10) "DHL" else "FEDEX"

        val trkConfidence = obj["trackingConfidence"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
            ?: obj["confidence"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull() ?: 0.90

        val candidate = com.example.data.TrackingCandidate(
            carrier = carrierDetected,
            trackingNumber = cleanAwb,
            confidence = trkConfidence,
            score = (trkConfidence * 100).toInt(),
            source = "VISION",
            context = obj["evidence"]?.jsonPrimitive?.contentOrNull,
            isValid = trkConfidence >= 0.50
        )

        val isCandidateValid = AwbValidator.validateTrackingCandidate(candidate)
        val statusVal = if (isCandidateValid) "OCZEKIWANIE" else "WYMAGA POTWIERDZENIA"

        val geminiColli = obj["colli"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
        val geminiWeight = obj["weightKg"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
            ?: obj["weight"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
        var sectorVal = obj["sector"]?.jsonPrimitive?.contentOrNull?.trim() ?: "BRAK"

        val localMatch = localOcrEntries.find { it.awb == cleanAwb }

        val resolvedColli: Int? = localMatch?.colli ?: geminiColli
        val colliSrc: String = if (localMatch?.colli != null) localMatch.colliSource.ifEmpty { "OCR" } else if (geminiColli != null) "GEMINI" else "NONE"

        val resolvedWeight: Double? = localMatch?.weight ?: geminiWeight
        val weightSrc: String = if (localMatch?.weight != null) localMatch.weightSource.ifEmpty { "OCR" } else if (geminiWeight != null) "GEMINI" else "NONE"

        if ((sectorVal == "BRAK" || sectorVal.isBlank()) && localMatch != null && localMatch.dest != "BRAK") {
            sectorVal = localMatch.dest
        }

        val awbSrc = localMatch?.awbSource ?: "VISION"
        Log.d("AwbDataFlow", "Gemini Pipeline -> AWB: $cleanAwb (src: $awbSrc), CARRIER: $carrierDetected, COLLI: $resolvedColli, WEIGHT: $resolvedWeight, STATUS: $statusVal")

        mapOf(
            "awb" to cleanAwb,
            "colli" to (resolvedColli?.toString() ?: ""),
            "weight" to (resolvedWeight?.toString() ?: ""),
            "sector" to sectorVal,
            "status" to statusVal,
            "carrier" to carrierDetected,
            "confidence" to trkConfidence.toString(),
            "score" to ((trkConfidence * 100).toInt()).toString(),
            "awbSource" to awbSrc,
            "colliSource" to colliSrc,
            "weightSource" to weightSrc,
            "rejectionReason" to (if (isCandidateValid) "" else "Wymaga weryfikacji operatora (niski wskaźnik dopasowania)")
        )
    }
}

suspend fun testGeminiApiKey(customApiKey: String = ""): Pair<Boolean, String> = withContext(Dispatchers.IO) {
    val apiKey = getEffectiveApiKey(customApiKey)
    var lastErrorDetail = ""

    if (apiKey.isNotEmpty()) {
        val request = GenerateContentRequest(
            contents = listOf(
                Content(parts = listOf(Part(text = "Odpowiedz jedno słowo: OK")))
            )
        )
        val modelsToTry = listOf("gemini-3.8-flash", "gemini-3.5-flash-lite")

        for (model in modelsToTry) {
            try {
                val (response, endpointLabel) = generateWithConfiguredKey(
                    apiKey = apiKey,
                    model = model,
                    request = request
                )
                val reply = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text?.trim() ?: ""
                if (reply.isNotBlank()) {
                    return@withContext Pair(true, "$endpointLabel OK (Model: $model, Odpowiedź: $reply)")
                }
            } catch (ce: CancellationException) {
                if (ce !is TimeoutCancellationException) throw ce
                lastErrorDetail = "Przekroczono limit czasu (60s)"
            } catch (e: retrofit2.HttpException) {
                lastErrorDetail = extractGoogleErrorMessage(e)
            } catch (e: Exception) {
                Log.e(TAG, "Configured Gemini key test failed for model=$model", e)
                lastErrorDetail = e.localizedMessage ?: e.message ?: "Błąd sieci"
            }
        }
    }

    // Primary / fallback path via provisioned Firebase AI Logic (gemini-3.8-flash)
    return@withContext try {
        val response = withTimeout(AI_TIMEOUT_MS) {
            FirebaseGeminiModels.flashModel.generateContent("Odpowiedz jedno słowo: OK")
        }
        val reply = response.text?.trim().orEmpty()
        if (reply.isNotBlank()) {
            val detail = if (lastErrorDetail.isBlank()) {
                "FIREBASE AI LOGIC OK (gemini-3.8-flash, odpowiedź: $reply)"
            } else {
                "FIREBASE AI LOGIC OK (gemini-3.8-flash — aktywne połączenie rezerwowe, odpowiedź: $reply; klucz: $lastErrorDetail)"
            }
            Pair(true, detail)
        } else {
            val suffix = if (lastErrorDetail.isNotBlank()) " Ostatni komunikat klucza: $lastErrorDetail" else ""
            Pair(false, "Firebase AI Logic zwróciło pustą odpowiedź.$suffix")
        }
    } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Firebase AI Logic test timed out", e)
        Pair(false, "Przekroczono limit czasu połączenia z Gemini 3.8 (60s).")
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Log.e(TAG, "Firebase AI Logic test failed", e)
        val fbErr = e.localizedMessage ?: e.message ?: "sprawdź połączenie"
        val keyHint = if (lastErrorDetail.isNotBlank()) " | REST: $lastErrorDetail" else ""
        Pair(false, "Błąd Gemini 3.8 / Firebase AI Logic: $fbErr$keyHint")
    }
}

data class ImageAnalysisResult(
    val items: List<Map<String, String>>,
    val debugReport: com.example.data.OcrParsingDebugReport? = null
)

private val VISION_LOGISTICS_PROMPT = """
    Jesteś wyspecjalizowanym systemem OCR i Vision AI do logistyki magazynowej (FedEx, DHL, manifesty celne, etykiety kurierskie, arkusze Excel).

    Przeanalizuj przesłane zdjęcie etykiety lub dokumentu.

    ZASADY WYODRĘBNIANIA:
    1. 'carrier': 'FEDEX', 'DHL' lub 'UNKNOWN'.
    2. 'trackingNumber': Główny numer listu przewozowego / HAWB / TRK# (DHL = 10 cyfr, FedEx = 12, 15, 20 lub 22 cyfry).
       - FedEx: preferuj 12 cyfr z nagłówka 'TRK#' (np. '7948 0175 0851' -> '794801750851').
       - DHL: preferuj 10 cyfr z nagłówka 'WAYBILL' (np. '47 4503 5514' -> '4745035514').
       - BEZWZGLĘDNIE ODRZUCAJ: numery telefonów (np. 501234567), kody pocztowe (np. 02-672, PL-WRO-GTO), numery referencyjne PO/Inv/CAD, daty (np. 15AUG26, 04JUN11), wymiary (10x10x10), oznaczenia ramp/lotnisk (YVR, Patton), kody kreskowe 2D/DataMatrix.
       - Jeśli brak pewnego numeru przesyłki, zwróć null.
    3. 'colli': Całkowita liczba paczek/opakowań (np. 'Piece 1 OF 3' -> 3, 'Pieces: 2' -> 2, 'Colli: 3' -> 3).
       - JEŚLI BRAK WIDOCZNEJ INFORMACJI O ILOŚCI SZTUK, ZWRÓĆ null. NIGDY nie wpisuj 1 jako domyślnej wartości.
    4. 'weightKg': Masa przesyłki wyłącznie w kilogramach (KG) jako liczba (np. '14.50 kg' -> 14.5, '12,5' -> 12.5, '2.5 kg' -> 2.5). ZAWSZE TYLKO W KILOGRAMACH (KG).
       - JEŚLI BRAK WIDOCZNEJ INFORMACJI O WADZE, ZWRÓĆ null. NIGDY nie wpisuj 1.0 jako domyślnej wartości.
    5. 'confidence': Twoja ogólna pewność odczytu (0.0 do 1.0).
    6. 'trackingConfidence': Pewność numeru trackingowego (0.0 do 1.0).
    7. 'colliConfidence': Pewność ilości colli (0.0 do 1.0).
    8. 'weightConfidence': Pewność wagi (0.0 do 1.0).
    9. 'sector': Sektor magazynu jeśli widoczny (np. 'PATON', 'B25', 'B10', 'WC'), w przeciwnym razie 'BRAK'.
    10. 'evidence': Krótki fragment tekstu z etykiety potwierdzający numer listu.

    Zwróć wynik jako tablicę JSON obiektów. Jeśli na zdjęciu jest jedna etykieta, zwróć tablicę z 1 obiektem.
""".trimIndent()

suspend fun analyzePackageImageWithDebug(
    bitmap: Bitmap,
    customApiKey: String = "",
    customOpenAiKey: String = "",
    allowOpenAiVision: Boolean = false
): ImageAnalysisResult = withContext(Dispatchers.IO) {
    val apiKey = getEffectiveApiKey(customApiKey)

    var localOcrEntries = emptyList<com.example.data.ParsedPackageEntry>()
    var debugReport: com.example.data.OcrParsingDebugReport? = null

    try {
        val enhancedBitmap = com.example.util.OcrImageEnhancer.enhanceBitmapForOcr(bitmap)
        val inputImage = InputImage.fromBitmap(enhancedBitmap, 0)
        val textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val barcodeScanner = BarcodeScanning.getClient()

        val visionText = textRecognizer.process(inputImage).await()
        val barcodes = barcodeScanner.process(inputImage).await()

        val detectedBarcodeAwbs = barcodes.mapNotNull { barcode ->
            barcode.rawValue?.trim()?.let { raw ->
                val clean = AwbValidator.cleanAwb(raw)
                val check = AwbValidator.validateAwbCarrier(clean)
                if (check.valid) check.cleanedAwb else null
            }
        }

        debugReport = AwbValidator.parseDocumentCandidatesWithDebug(
            fullText = visionText.text,
            barcodes = detectedBarcodeAwbs
        )

        localOcrEntries = AwbValidator.extractSmartPackageEntriesFromText(
            fullText = visionText.text,
            detectedAwbs = detectedBarcodeAwbs,
            defaultStatus = "OCZEKIWANIE"
        )
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Log.e(TAG, "Local MLKit OCR failed", e)
    }

    if (apiKey.isNotEmpty()) {
        // Configured API key path (supports AQ. and AIza keys with gemini-3.8-flash)
        val schema = buildJsonObject {
            put("type", "ARRAY")
            putJsonObject("items") {
                put("type", "OBJECT")
                putJsonObject("properties") {
                    putJsonObject("carrier") { put("type", "STRING") }
                    putJsonObject("trackingNumber") { put("type", "STRING") }
                    putJsonObject("colli") { put("type", "INTEGER") }
                    putJsonObject("weightKg") { put("type", "NUMBER") }
                    putJsonObject("confidence") { put("type", "NUMBER") }
                    putJsonObject("trackingConfidence") { put("type", "NUMBER") }
                    putJsonObject("colliConfidence") { put("type", "NUMBER") }
                    putJsonObject("weightConfidence") { put("type", "NUMBER") }
                    putJsonObject("sector") { put("type", "STRING") }
                    putJsonObject("evidence") { put("type", "STRING") }
                }
            }
        }

        val request = GenerateContentRequest(
            contents = listOf(
                Content(
                    parts = listOf(
                        Part(text = VISION_LOGISTICS_PROMPT),
                        Part(inlineData = InlineData("image/jpeg", bitmap.toBase64()))
                    )
                )
            ),
            generationConfig = GenerationConfig(
                responseMimeType = "application/json",
                responseSchema = schema
            )
        )

        val modelsToTry = listOf("gemini-3.8-flash", "gemini-3.5-flash-lite")
        for (model in modelsToTry) {
            try {
                val (response, _) = generateWithConfiguredKey(
                    apiKey = apiKey,
                    model = model,
                    request = request
                )
                val text = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text ?: "[]"
                val parsed = parseVisionJsonItems(text, localOcrEntries)
                if (parsed.isNotEmpty()) {
                    return@withContext ImageAnalysisResult(items = parsed, debugReport = debugReport)
                }
            } catch (ce: CancellationException) {
                if (ce !is TimeoutCancellationException) throw ce
                Log.e(TAG, "Configured API key vision timed out", ce)
            } catch (e: Exception) {
                Log.e(TAG, "Configured API key vision failed for model=$model", e)
            }
        }
    }

    // Cloud AI via Firebase AI Logic (gemini-3.8-flash structured JSON)
    try {
        val scaled = scaleBitmapForOcr(bitmap, 1600)
        val response = withTimeout(AI_TIMEOUT_MS) {
            FirebaseGeminiModels.visionStructuredModel.generateContent(
                content {
                    image(scaled)
                    text(VISION_LOGISTICS_PROMPT)
                }
            )
        }
        if (scaled !== bitmap && !scaled.isRecycled) {
            scaled.recycle()
        }
        val jsonText = response.text
        if (!jsonText.isNullOrBlank()) {
            val parsed = parseVisionJsonItems(jsonText, localOcrEntries)
            if (parsed.isNotEmpty()) {
                return@withContext ImageAnalysisResult(items = parsed, debugReport = debugReport)
            }
        }
    } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Firebase AI Logic vision timed out", e)
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Log.e(TAG, "Firebase AI Logic vision failed", e)
    }

    val effectiveOpenAiKey = OpenAiService.getEffectiveOpenAiKey(customOpenAiKey)
    if (allowOpenAiVision && effectiveOpenAiKey.isNotBlank()) {
        try {
            val openAiItems = OpenAiService.analyzePackageImageWithOpenAi(bitmap, effectiveOpenAiKey)
            if (openAiItems.isNotEmpty()) {
                Log.d("AwbDataFlow", "Dual-AI Collaboration: OpenAI Vision processed ${openAiItems.size} entries")
                return@withContext ImageAnalysisResult(items = openAiItems, debugReport = debugReport)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "OpenAI fallback failed", e)
        }
    }

    if (localOcrEntries.isNotEmpty()) {
        val items = localOcrEntries.map { entry ->
            Log.d("AwbDataFlow", "Local OCR Fallback -> AWB: ${entry.awb} (src: ${entry.awbSource}), COLLI: ${entry.colli} (src: ${entry.colliSource}), WEIGHT: ${entry.weight} (src: ${entry.weightSource})")
            mapOf(
                "awb" to entry.awb,
                "colli" to (entry.colli?.toString() ?: ""),
                "weight" to (entry.weight?.toString() ?: ""),
                "sector" to entry.dest,
                "status" to entry.status,
                "carrier" to entry.carrier,
                "confidence" to entry.confidence.toString(),
                "score" to entry.score.toString(),
                "awbSource" to entry.awbSource,
                "colliSource" to entry.colliSource,
                "weightSource" to entry.weightSource,
                "rejectionReason" to (entry.rejectionReason ?: "")
            )
        }
        return@withContext ImageAnalysisResult(items = items, debugReport = debugReport)
    }

    ImageAnalysisResult(items = emptyList(), debugReport = debugReport)
}

suspend fun analyzePackageImage(
    bitmap: Bitmap,
    customApiKey: String = "",
    customOpenAiKey: String = "",
    allowOpenAiVision: Boolean = false
): List<Map<String, String>> {
    return analyzePackageImageWithDebug(bitmap, customApiKey, customOpenAiKey, allowOpenAiVision).items
}

suspend fun queryWithSearchGrounding(prompt: String, customApiKey: String = ""): String = withContext(Dispatchers.IO) {
    val apiKey = getEffectiveApiKey(customApiKey)
    if (apiKey.isNotEmpty()) {
        val request = GenerateContentRequest(
            contents = listOf(Content(parts = listOf(Part(text = prompt)))),
            tools = listOf(Tool(googleSearch = buildJsonObject {}))
        )
        val modelsToTry = listOf("gemini-3.8-flash", "gemini-3.5-flash-lite")
        for (model in modelsToTry) {
            try {
                val (response, _) = generateWithConfiguredKey(
                    apiKey = apiKey,
                    model = model,
                    request = request
                )
                val text = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
                if (!text.isNullOrBlank()) return@withContext text
            } catch (ce: CancellationException) {
                if (ce !is TimeoutCancellationException) throw ce
            } catch (e: Exception) {
                Log.e(TAG, "queryWithSearchGrounding custom key failed", e)
            }
        }
    }

    return@withContext try {
        val response = withTimeout(AI_TIMEOUT_MS) {
            FirebaseGeminiModels.flashModel.generateContent(prompt)
        }
        response.text?.takeIf { it.isNotBlank() } ?: "Brak wyników zapytania AI."
    } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "queryWithSearchGrounding timed out", e)
        "Przekroczono limit czasu zapytania (60s)."
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Log.e(TAG, "queryWithSearchGrounding failed", e)
        "Błąd AI: ${e.localizedMessage ?: "nie udało się wykonać zapytania."}"
    }
}

suspend fun deepAnalyzeWithHighThinking(prompt: String, customApiKey: String = ""): String = withContext(Dispatchers.IO) {
    val apiKey = getEffectiveApiKey(customApiKey)
    if (apiKey.isNotEmpty()) {
        val request = GenerateContentRequest(
            contents = listOf(Content(parts = listOf(Part(text = prompt)))),
            thinkingConfig = ThinkingConfig(thinkingLevel = "HIGH")
        )
        val modelsToTry = listOf("gemini-3.8-flash", "gemini-3.5-flash-lite")
        for (model in modelsToTry) {
            try {
                val (response, _) = generateWithConfiguredKey(
                    apiKey = apiKey,
                    model = model,
                    request = request
                )
                val text = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
                if (!text.isNullOrBlank()) return@withContext text
            } catch (ce: CancellationException) {
                if (ce !is TimeoutCancellationException) throw ce
            } catch (e: Exception) {
                Log.e(TAG, "deepAnalyzeWithHighThinking custom key failed", e)
            }
        }
    }

    return@withContext try {
        val response = withTimeout(AI_TIMEOUT_MS) {
            FirebaseGeminiModels.flashModel.generateContent(prompt)
        }
        response.text?.takeIf { it.isNotBlank() } ?: "Model zwrócił pustą odpowiedź."
    } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "deepAnalyzeWithHighThinking timed out", e)
        "Przekroczono limit czasu głębokiej analizy (60s)."
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Log.e(TAG, "deepAnalyzeWithHighThinking failed", e)
        "Błąd analizy AI: ${e.localizedMessage ?: "spróbuj ponownie."}"
    }
}

suspend fun fastClassifyText(prompt: String, customApiKey: String = ""): String = withContext(Dispatchers.IO) {
    val apiKey = getEffectiveApiKey(customApiKey)
    if (apiKey.isNotEmpty()) {
        val request = GenerateContentRequest(
            contents = listOf(Content(parts = listOf(Part(text = prompt))))
        )
        val modelsToTry = listOf("gemini-3.5-flash-lite", "gemini-3.8-flash")
        for (model in modelsToTry) {
            try {
                val (response, _) = generateWithConfiguredKey(
                    apiKey = apiKey,
                    model = model,
                    request = request
                )
                val text = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
                if (!text.isNullOrBlank()) return@withContext text
            } catch (ce: CancellationException) {
                if (ce !is TimeoutCancellationException) throw ce
            } catch (e: Exception) {
                Log.e(TAG, "fastClassifyText custom key failed", e)
            }
        }
    }

    return@withContext try {
        val response = withTimeout(AI_TIMEOUT_MS) {
            FirebaseGeminiModels.flashLiteModel.generateContent(prompt)
        }
        response.text?.takeIf { it.isNotBlank() } ?: "Brak klasyfikacji."
    } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "fastClassifyText timed out", e)
        "Przekroczono limit czasu klasyfikacji (60s)."
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Log.e(TAG, "fastClassifyText failed", e)
        "Błąd klasyfikacji: ${e.localizedMessage ?: "spróbuj ponownie."}"
    }
}
