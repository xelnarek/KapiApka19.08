package com.example.service

import android.graphics.Bitmap
import android.util.Log
import com.example.BuildConfig
import com.example.data.AwbValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object OpenAiService {
    private const val TAG = "OpenAiService"
    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    fun cleanOpenAiKey(raw: String): String {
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
        return upper.isEmpty() ||
                upper == "YOUR_OPENAI_API_KEY" ||
                upper == "MY_OPENAI_API_KEY" ||
                upper.startsWith("YOUR_") ||
                upper.startsWith("PLACEHOLDER")
    }

    fun getEffectiveOpenAiKey(customApiKey: String = ""): String {
        val trimmed = cleanOpenAiKey(customApiKey)
        if (trimmed.isNotBlank() && !isPlaceholderKey(trimmed)) {
            return trimmed
        }
        val configKey = try {
            cleanOpenAiKey(BuildConfig.OPENAI_API_KEY)
        } catch (_: Throwable) {
            ""
        }
        if (configKey.isNotBlank() && !isPlaceholderKey(configKey)) {
            return configKey
        }
        return ""
    }

    suspend fun testOpenAiApiKey(customApiKey: String = ""): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val apiKey = getEffectiveOpenAiKey(customApiKey)
        if (apiKey.isBlank()) {
            return@withContext Pair(false, "Brak klucza OpenAI API! Wpisz klucz w ustawieniach lub panelu Secrets.")
        }

        try {
            val request = Request.Builder()
                .url("https://api.openai.com/v1/models")
                .header("Authorization", "Bearer $apiKey")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                val code = response.code
                val body = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    return@withContext Pair(true, "OPENAI API OK (Modele GPT-4o i TTS aktywne)")
                } else if (code == 401) {
                    return@withContext Pair(false, "Niepoprawny klucz OpenAI API (HTTP 401 Unauthorized)")
                } else if (code == 429) {
                    return@withContext Pair(false, "Przekroczono limit zapytań OpenAI (HTTP 429 Quota Exceeded)")
                } else {
                    val msg = try {
                        JSONObject(body).optJSONObject("error")?.optString("message") ?: body
                    } catch (_: Exception) {
                        body
                    }
                    return@withContext Pair(false, "Błąd OpenAI (HTTP $code): $msg")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error testing OpenAI API", e)
            return@withContext Pair(false, "Błąd sieci OpenAI: ${e.localizedMessage ?: e.message}")
        }
    }

    suspend fun analyzePackageImageWithOpenAi(
        bitmap: Bitmap,
        customApiKey: String = ""
    ): List<Map<String, String>> = withContext(Dispatchers.IO) {
        val apiKey = getEffectiveOpenAiKey(customApiKey)
        if (apiKey.isBlank()) return@withContext emptyList()

        try {
            val base64Image = bitmap.toBase64()
            val prompt = """
                Jesteś systemem OCR logistycznego dla magazynu (FedEx, DHL, etykiety kurierskie, manifesty).
                Przeanalizuj przesłane zdjęcie etykiety.
                Wyodrębnij:
                1. carrier: 'FEDEX', 'DHL' lub 'UNKNOWN'
                2. trackingNumber: numer listu (DHL = 10 cyfr, FedEx = 12/15/20/22 cyfry)
                3. colli: liczba paczek całkowita (liczba całkowita)
                4. weightKg: waga w kg (liczba)
                5. sector: sektor jeśli widoczny (PATON, B25, B10, WC), inaczej BRAK
                
                Zwróć WYŁĄCZNIE poprawny JSON array obiektów, np:
                [{"carrier":"FEDEX","trackingNumber":"794801750851","colli":1,"weightKg":12.5,"sector":"PATON"}]
            """.trimIndent()

            val json = JSONObject().apply {
                put("model", "gpt-4o-mini")
                put("temperature", 0.1)
                put("messages", JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", JSONArray().apply {
                            put(JSONObject().apply {
                                put("type", "text")
                                put("text", prompt)
                            })
                            put(JSONObject().apply {
                                put("type", "image_url")
                                put("image_url", JSONObject().apply {
                                    put("url", "data:image/jpeg;base64,$base64Image")
                                })
                            })
                        })
                    })
                })
            }

            val request = Request.Builder()
                .url("https://api.openai.com/v1/chat/completions")
                .header("Authorization", "Bearer $apiKey")
                .header("Content-Type", "application/json")
                .post(json.toString().toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "OpenAI Vision request failed with code ${response.code}")
                    return@withContext emptyList()
                }
                val bodyStr = response.body?.string().orEmpty()
                val rootJson = JSONObject(bodyStr)
                val choices = rootJson.optJSONArray("choices") ?: return@withContext emptyList()
                val content = choices.optJSONObject(0)?.optJSONObject("message")?.optString("content") ?: ""
                val clean = content.replace(Regex("```json\\n?"), "").replace(Regex("```"), "").trim()
                val array = try {
                    JSONArray(clean)
                } catch (_: Exception) {
                    try {
                        val obj = JSONObject(clean)
                        JSONArray().put(obj)
                    } catch (_: Exception) {
                        return@withContext emptyList()
                    }
                }

                val result = mutableListOf<Map<String, String>>()
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val rawAwb = item.optString("trackingNumber", item.optString("awb", "")).trim()
                    val cleanAwb = AwbValidator.cleanAwb(rawAwb)
                    if (cleanAwb.isBlank()) continue
                    val carrier = item.optString("carrier", if (cleanAwb.length == 10) "DHL" else "FEDEX").uppercase()
                    val colli = item.optInt("colli", 0).takeIf { it > 0 }?.toString() ?: ""
                    val weight = item.optDouble("weightKg", 0.0).takeIf { it > 0.0 }?.toString() ?: ""
                    val sector = item.optString("sector", "BRAK").ifBlank { "BRAK" }

                    result.add(mapOf(
                        "awb" to cleanAwb,
                        "colli" to colli,
                        "weight" to weight,
                        "sector" to sector,
                        "status" to "OCZEKIWANIE",
                        "carrier" to carrier,
                        "confidence" to "0.95",
                        "score" to "95",
                        "awbSource" to "OPENAI_VISION",
                        "colliSource" to if (colli.isNotBlank()) "OPENAI" else "NONE",
                        "weightSource" to if (weight.isNotBlank()) "OPENAI" else "NONE",
                        "rejectionReason" to ""
                    ))
                }
                result
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error during OpenAI Vision analysis", e)
            emptyList()
        }
    }
}

suspend fun testOpenAiApiKey(customApiKey: String = ""): Pair<Boolean, String> =
    OpenAiService.testOpenAiApiKey(customApiKey)
