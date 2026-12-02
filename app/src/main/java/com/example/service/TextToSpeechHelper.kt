package com.example.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class TextToSpeechHelper(private val context: Context) : TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    @Volatile
    private var isReady = false
    private val pendingLock = Any()
    private val pendingSpeeches = ArrayDeque<Pair<String, String>>()
    private var mediaPlayer: MediaPlayer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var toneGenerator: ToneGenerator? = try {
        ToneGenerator(AudioManager.STREAM_MUSIC, 100)
    } catch (e: Exception) {
        try {
            ToneGenerator(AudioManager.STREAM_NOTIFICATION, 100)
        } catch (_: Exception) {
            null
        }
    }

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    // Pre-computed high-fidelity PCM audio buffers for instant zero-latency feedback
    private val successPcmBuffer: ShortArray by lazy { generateSuccessPcm() }
    private val duplicatePcmBuffer: ShortArray by lazy { generateDuplicatePcm() }
    private val errorPcmBuffer: ShortArray by lazy { generateErrorPcm() }
    private val completePcmBuffer: ShortArray by lazy { generateCompletePcm() }
    private val syncPcmBuffer: ShortArray by lazy { generateSyncPcm() }

    init {
        initTtsEngine()
    }

    private fun initTtsEngine() {
        runCatching {
            tts = TextToSpeech(context.applicationContext, this)
        }.onFailure {
            Log.w("AudioEngine", "TextToSpeech engine creation failed: ${it.message}")
        }
    }

    fun isEngineReady(): Boolean = isReady && tts != null

    fun isPcmAudioAvailable(): Boolean = toneGenerator != null || isReady

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            runCatching {
                tts?.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
            }
            val candidateLocales = listOf(
                Locale.forLanguageTag("pl-PL"),
                Locale.forLanguageTag("pl"),
                Locale.getDefault(),
                Locale.US
            )
            for (locale in candidateLocales) {
                val result = runCatching { tts?.setLanguage(locale) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
                if (result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED) {
                    break
                }
            }
            isReady = true
            val queued = synchronized(pendingLock) {
                val copy = pendingSpeeches.toList()
                pendingSpeeches.clear()
                copy
            }
            queued.forEachIndexed { index, (queuedText, queuedVoiceMode) ->
                speakLocal(
                    spokenText = queuedText,
                    voiceMode = queuedVoiceMode,
                    queueMode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
                )
            }
        } else {
            Log.w("AudioEngine", "TextToSpeech init returned status=$status")
            isReady = false
        }
    }

    /**
     * SUKCES / PRZYJĘCIE (Accepted / Zostaje / Sektor)
     * "Optic Crystal Triad" - Luksusowy, trójtonowy wznoszący akord dzwonkowy (F#6 -> B6 -> D#7).
     * Wyjątkowo czysty, przestrzenny i natychmiastowo potwierdzający poprawny skan.
     */
    fun playBeepSuccess() {
        playPcmTone(successPcmBuffer) {
            try {
                toneGenerator?.startTone(ToneGenerator.TONE_PROP_ACK, 85)
            } catch (_: Exception) {
                try { toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 75) } catch (_: Exception) {}
            }
        }
    }

    /**
     * DUPLIKAT (Paczka już wydana / Skan powtórzony)
     * "Radar Double-Chirp Alert" - Dynamiczny, dwustopniowy impuls sonarowy (1318 Hz -> 1046 Hz x2).
     * Rytmiczny sygnał ostrzegawczy z wyraźną przerwą, jednoznacznie informujący o powtórce.
     */
    fun playBeepDuplicate() {
        playPcmTone(duplicatePcmBuffer) {
            ioScope.launch {
                try {
                    toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP2, 70)
                    kotlinx.coroutines.delay(100)
                    toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP2, 70)
                } catch (_: Exception) {
                    try { toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 60) } catch (_: Exception) {}
                }
            }
        }
    }

    /**
     * BŁĄD / BRAK W BAZIE / ODRZUCENIE
     * "Sub-Industrial Rejection Clunk" - Masywny, dwutaktowy niski ton z basowym zjazdem (293Hz/207Hz -> 90Hz).
     * Bezdyskusyjny, niski i wyrazisty sygnał odrzucenia (Access Denied).
     */
    fun playBeepError() {
        playPcmTone(errorPcmBuffer) {
            try {
                toneGenerator?.startTone(ToneGenerator.TONE_SUP_ERROR, 220)
            } catch (_: Exception) {
                try { toneGenerator?.startTone(ToneGenerator.TONE_CDMA_SOFT_ERROR_LITE, 200) } catch (_: Exception) {}
            }
        }
    }

    /**
     * KOMPLET / ZAMKNIĘCIE KONTENERA / RAPORT 100%
     * "Emerald Resolution Quad" - Czterotonowy akord domknięcia (F#6 -> A#6 -> C#7 -> F#7).
     */
    fun playBeepComplete() {
        playPcmTone(completePcmBuffer) {
            try {
                toneGenerator?.startTone(ToneGenerator.TONE_PROP_ACK, 120)
            } catch (_: Exception) {
                try { toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 100) } catch (_: Exception) {}
            }
        }
    }

    /**
     * SYNCHRONIZACJA CHMURY / POŁĄCZENIE LIVE
     * "Soft Telemetry Ping" - Subtelny dwutonowy impuls potwierdzenia chmury.
     */
    fun playBeepSync() {
        playPcmTone(syncPcmBuffer) {
            try {
                toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 70)
            } catch (_: Exception) {}
        }
    }

    private fun playPcmTone(samples: ShortArray, fallback: () -> Unit) {
        ioScope.launch {
            var played = false
            try {
                val audioTrack = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(44100)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(samples.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                audioTrack.write(samples, 0, samples.size)
                audioTrack.play()
                played = true

                val durationMs = (samples.size.toDouble() / 44100.0 * 1000).toLong() + 50
                kotlinx.coroutines.delay(durationMs)
                try {
                    audioTrack.stop()
                    audioTrack.release()
                } catch (_: Exception) {}
            } catch (e: Exception) {
                Log.w("AudioEngine", "AudioTrack play failed, fallback triggered: ${e.message}")
            }

            if (!played) {
                fallback()
            }
        }
    }

    // 1. Studio Synthesizer: Optic Crystal Triad (F#6 1480Hz -> B6 1975Hz -> D#7 2489Hz + Shimmer)
    private fun generateSuccessPcm(): ShortArray {
        val sampleRate = 44100
        val totalDurationMs = 150
        val totalSamples = (sampleRate * totalDurationMs / 1000)
        val buffer = ShortArray(totalSamples)

        val tNote1 = (sampleRate * 0.035).toInt() // 0-35ms
        val tNote2 = (sampleRate * 0.070).toInt() // 35-70ms

        for (i in 0 until totalSamples) {
            val t = i.toDouble() / sampleRate
            val sampleVal: Double = when {
                i < tNote1 -> {
                    // Note 1: F#6 (1480 Hz) with soft bell attack
                    val localT = t
                    val env = minOf(1.0, i / (sampleRate * 0.004)) * exp(-localT * 6.0)
                    val fundamental = sin(2.0 * PI * 1480.0 * localT)
                    val harmonic = 0.20 * sin(2.0 * PI * 2960.0 * localT)
                    (fundamental + harmonic) * env
                }
                i < tNote2 -> {
                    // Note 2: B6 (1975 Hz)
                    val localT = (i - tNote1).toDouble() / sampleRate
                    val env = minOf(1.0, (i - tNote1) / (sampleRate * 0.004)) * exp(-localT * 8.0)
                    val fundamental = sin(2.0 * PI * 1975.0 * localT)
                    val harmonic = 0.25 * sin(2.0 * PI * 3950.0 * localT)
                    (fundamental + harmonic) * env
                }
                else -> {
                    // Note 3: D#7 (2489 Hz) resolving + crystal shimmer F#7 (2960 Hz)
                    val localT = (i - tNote2).toDouble() / sampleRate
                    val env = minOf(1.0, (i - tNote2) / (sampleRate * 0.005)) * exp(-localT * 16.0)
                    val fundamental = 0.85 * sin(2.0 * PI * 2489.0 * localT)
                    val shimmer = 0.25 * sin(2.0 * PI * 2960.0 * localT)
                    val highSparkle = 0.10 * sin(2.0 * PI * 4978.0 * localT)
                    (fundamental + shimmer + highSparkle) * env
                }
            }
            val edgeFade = when {
                i < (sampleRate * 0.003) -> i.toDouble() / (sampleRate * 0.003)
                i > totalSamples - (sampleRate * 0.005) -> (totalSamples - i).toDouble() / (sampleRate * 0.005)
                else -> 1.0
            }
            buffer[i] = ((sampleVal * edgeFade).coerceIn(-1.0, 1.0) * Short.MAX_VALUE * 0.92).toInt().toShort()
        }
        return buffer
    }

    // 2. Studio Synthesizer: Radar Double-Chirp Alert (1318Hz -> 1046Hz pitch drop x2)
    private fun generateDuplicatePcm(): ShortArray {
        val sampleRate = 44100
        val totalDurationMs = 180
        val totalSamples = (sampleRate * totalDurationMs / 1000)
        val buffer = ShortArray(totalSamples)

        val pulse1End = (sampleRate * 0.055).toInt()
        val pauseEnd = (sampleRate * 0.095).toInt()

        for (i in 0 until totalSamples) {
            val sampleVal: Double = when {
                i < pulse1End -> {
                    // Chirp 1: 1318 Hz sliding down to 1046 Hz
                    val progress = i.toDouble() / pulse1End
                    val freq = 1318.0 - (272.0 * progress)
                    val localT = i.toDouble() / sampleRate
                    val env = minOf(1.0, i / (sampleRate * 0.004)) * (1.0 - progress * 0.4)
                    val tone = 0.85 * sin(2.0 * PI * freq * localT) + 0.15 * sin(2.0 * PI * freq * 2.0 * localT)
                    tone * env
                }
                i < pauseEnd -> 0.0
                else -> {
                    // Chirp 2: Second distinct warning pulse with resonance
                    val remain = totalSamples - pauseEnd
                    val progress = (i - pauseEnd).toDouble() / remain
                    val freq = 1318.0 - (272.0 * progress)
                    val localT = (i - pauseEnd).toDouble() / sampleRate
                    val env = minOf(1.0, (i - pauseEnd) / (sampleRate * 0.004)) * (1.0 - progress)
                    val tone = 0.85 * sin(2.0 * PI * freq * localT) + 0.20 * sin(2.0 * PI * freq * 2.0 * localT)
                    tone * env
                }
            }
            val edgeFade = when {
                i < (sampleRate * 0.003) -> i.toDouble() / (sampleRate * 0.003)
                i > totalSamples - (sampleRate * 0.005) -> (totalSamples - i).toDouble() / (sampleRate * 0.005)
                else -> 1.0
            }
            buffer[i] = ((sampleVal * edgeFade).coerceIn(-1.0, 1.0) * Short.MAX_VALUE * 0.92).toInt().toShort()
        }
        return buffer
    }

    // 3. Studio Synthesizer: Sub-Industrial Rejection Clunk (293Hz/207Hz tritone dissonance -> 90Hz sub-bass)
    private fun generateErrorPcm(): ShortArray {
        val sampleRate = 44100
        val totalDurationMs = 230
        val totalSamples = (sampleRate * totalDurationMs / 1000)
        val buffer = ShortArray(totalSamples)

        val splitPoint = (sampleRate * 0.080).toInt() // 80ms transient, 150ms bass drop

        for (i in 0 until totalSamples) {
            val sampleVal: Double = if (i < splitPoint) {
                // Stage 1: Harsh tritone chord (293 Hz [D4] + 207 Hz [G#3]) - authoritative alert punch
                val localT = i.toDouble() / sampleRate
                val progress = i.toDouble() / splitPoint
                val env = minOf(1.0, i / (sampleRate * 0.005)) * (1.0 - progress * 0.3)
                val tone1 = 0.55 * sin(2.0 * PI * 293.0 * localT)
                val tone2 = 0.45 * sin(2.0 * PI * 207.0 * localT) // tritone dissonance
                val harmonic = 0.20 * sin(2.0 * PI * 586.0 * localT)
                (tone1 + tone2 + harmonic) * env
            } else {
                // Stage 2: Heavy sub-bass slide 185 Hz -> 90 Hz
                val remain = totalSamples - splitPoint
                val progress = (i - splitPoint).toDouble() / remain
                val localT = (i - splitPoint).toDouble() / sampleRate
                val freq = 185.0 - (95.0 * progress)
                val env = minOf(1.0, (i - splitPoint) / (sampleRate * 0.005)) * (1.0 - progress)
                val subBass = 0.70 * sin(2.0 * PI * freq * localT)
                val satHarmonic = 0.30 * sin(2.0 * PI * freq * 2.0 * localT)
                (subBass + satHarmonic) * env
            }
            val edgeFade = when {
                i < (sampleRate * 0.003) -> i.toDouble() / (sampleRate * 0.003)
                i > totalSamples - (sampleRate * 0.005) -> (totalSamples - i).toDouble() / (sampleRate * 0.005)
                else -> 1.0
            }
            buffer[i] = ((sampleVal * edgeFade).coerceIn(-1.0, 1.0) * Short.MAX_VALUE * 0.92).toInt().toShort()
        }
        return buffer
    }

    // 4. Studio Synthesizer: Emerald Resolution Quad (F#6 -> A#6 -> C#7 -> F#7) for Container Complete / Report 100%
    private fun generateCompletePcm(): ShortArray {
        val sampleRate = 44100
        val totalDurationMs = 240
        val totalSamples = (sampleRate * totalDurationMs / 1000)
        val buffer = ShortArray(totalSamples)
        val notes = doubleArrayOf(1480.0, 1865.0, 2217.0, 2960.0)
        val stepSamples = totalSamples / notes.size

        for (i in 0 until totalSamples) {
            val idx = (i / stepSamples).coerceIn(0, notes.lastIndex)
            val localSamples = i - (idx * stepSamples)
            val localT = localSamples.toDouble() / sampleRate
            val freq = notes[idx]
            val decay = if (idx == notes.lastIndex) 9.0 else 12.0
            val env = minOf(1.0, localSamples / (sampleRate * 0.004)) * exp(-localT * decay)
            val fundamental = 0.80 * sin(2.0 * PI * freq * localT)
            val harmonic = 0.20 * sin(2.0 * PI * freq * 2.0 * localT)
            val edgeFade = when {
                i < (sampleRate * 0.003) -> i.toDouble() / (sampleRate * 0.003)
                i > totalSamples - (sampleRate * 0.006) -> (totalSamples - i).toDouble() / (sampleRate * 0.006)
                else -> 1.0
            }
            buffer[i] = (((fundamental + harmonic) * env * edgeFade).coerceIn(-1.0, 1.0) * Short.MAX_VALUE * 0.90).toInt().toShort()
        }
        return buffer
    }

    // 5. Studio Synthesizer: Soft Telemetry Cloud Sync Ping (1174 Hz -> 1760 Hz)
    private fun generateSyncPcm(): ShortArray {
        val sampleRate = 44100
        val totalDurationMs = 120
        val totalSamples = (sampleRate * totalDurationMs / 1000)
        val buffer = ShortArray(totalSamples)
        val split = totalSamples / 2

        for (i in 0 until totalSamples) {
            val freq = if (i < split) 1174.66 else 1760.0
            val localSamples = if (i < split) i else (i - split)
            val localT = localSamples.toDouble() / sampleRate
            val env = minOf(1.0, localSamples / (sampleRate * 0.004)) * exp(-localT * 16.0)
            val sampleVal = (0.85 * sin(2.0 * PI * freq * localT) + 0.15 * sin(2.0 * PI * freq * 2.0 * localT)) * env
            val edgeFade = when {
                i < (sampleRate * 0.003) -> i.toDouble() / (sampleRate * 0.003)
                i > totalSamples - (sampleRate * 0.004) -> (totalSamples - i).toDouble() / (sampleRate * 0.004)
                else -> 1.0
            }
            buffer[i] = ((sampleVal * edgeFade).coerceIn(-1.0, 1.0) * Short.MAX_VALUE * 0.82).toInt().toShort()
        }
        return buffer
    }

    internal fun shouldPreferOnlineTts(ttsMode: String, openAiKey: String): Boolean {
        return ttsMode.trim().equals("ONLINE", ignoreCase = true) && cleanApiKey(openAiKey).isNotBlank()
    }

    internal fun pendingQueueCountForTest(): Int = synchronized(pendingLock) { pendingSpeeches.size }

    private fun enqueuePendingSpeech(spokenText: String, voiceMode: String) {
        synchronized(pendingLock) {
            while (pendingSpeeches.size >= 4) {
                pendingSpeeches.removeFirst()
            }
            pendingSpeeches.addLast(spokenText to voiceMode)
        }
    }

    fun speak(
        text: String,
        voiceMode: String = "short", // "short" or "long"
        ttsMode: String = "AUTO",   // "AUTO", "ONLINE", "OFFLINE"
        openAiKey: String = "",
        openAiModel: String = "tts-1",
        openAiVoice: String = "nova"
    ) {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return

        val spokenText = normalizeTextForSpeech(cleanText, voiceMode)
        val sanitizedOpenAiKey = cleanApiKey(openAiKey)

        // Native offline TTS + PCM tones are primary in AUTO and OFFLINE modes for zero network latency.
        // OpenAI TTS runs only when ONLINE mode is explicitly selected with a valid key, falling back locally on error.
        if (shouldPreferOnlineTts(ttsMode, sanitizedOpenAiKey)) {
            ioScope.launch {
                val success = speakWithOpenAi(spokenText, sanitizedOpenAiKey, openAiModel, openAiVoice)
                if (!success) {
                    withContext(Dispatchers.Main) {
                        speakLocal(spokenText, voiceMode)
                    }
                }
            }
        } else {
            speakLocal(spokenText, voiceMode)
        }
    }

    private fun cleanApiKey(key: String): String {
        var k = key.trim().removeSurrounding("\"").removeSurrounding("'")
        if (k.startsWith("Bearer ", ignoreCase = true)) {
            k = k.substring(7).trim()
        }
        if (k.startsWith("MY_")) {
            k = k.substring(3).trim()
        }
        return k
    }

    private fun speakLocal(
        spokenText: String,
        voiceMode: String,
        queueMode: Int = TextToSpeech.QUEUE_FLUSH
    ) {
        if (!isReady) {
            enqueuePendingSpeech(spokenText, voiceMode)
            if (tts == null) {
                initTtsEngine()
            }
            return
        }
        val block = Runnable {
            val engine = tts
            if (engine == null) {
                enqueuePendingSpeech(spokenText, voiceMode)
                initTtsEngine()
                return@Runnable
            }
            val rate = if (voiceMode == "long") 0.95f else 1.05f
            engine.setSpeechRate(rate)
            val result = engine.speak(
                spokenText,
                queueMode,
                null,
                "tts_id_${System.currentTimeMillis()}"
            )
            if (result == TextToSpeech.ERROR) {
                Log.w("AudioEngine", "TextToSpeech.speak failed; reinitializing TTS engine")
                enqueuePendingSpeech(spokenText, voiceMode)
                isReady = false
                runCatching { engine.shutdown() }
                tts = null
                initTtsEngine()
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block.run()
        } else {
            mainHandler.post(block)
        }
    }

    private suspend fun speakWithOpenAi(
        text: String,
        apiKey: String,
        model: String,
        voice: String
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val validModel = if (model.isBlank() || model == "gpt-4o-mini-tts") "tts-1" else model
            val validVoice = if (voice.isBlank() || voice == "marin") "nova" else voice
            val json = JSONObject().apply {
                put("model", validModel)
                put("input", text)
                put("voice", validVoice)
                put("response_format", "mp3")
                put("speed", 1.0)
            }

            val requestBody = json.toString().toRequestBody("application/json".toMediaType())
            val request = Request.Builder()
                .url("https://api.openai.com/v1/audio/speech")
                .header("Authorization", "Bearer $apiKey")
                .header("Content-Type", "application/json")
                .post(requestBody)
                .build()

            val response = httpClient.newCall(request).execute()
            if (!response.isSuccessful) {
                val errorBody = response.body?.string() ?: ""
                Log.w("OpenAITTS", "Handled fallback due to API status: ${response.code} - $errorBody")
                return@withContext false
            }

            val audioBytes = response.body?.bytes() ?: return@withContext false
            val tempFile = File.createTempFile("tts_openai_", ".mp3", context.cacheDir)
            FileOutputStream(tempFile).use { it.write(audioBytes) }

            withContext(Dispatchers.Main) {
                playAudioFile(tempFile)
            }
            true
        } catch (e: Exception) {
            Log.w("OpenAITTS", "Handled exception during OpenAI TTS, fallback to system TTS: ${e.message}")
            false
        }
    }

    private fun playAudioFile(file: File) {
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(file.absolutePath)
                setOnCompletionListener { mp ->
                    runCatching { mp.release() }
                    if (mediaPlayer === mp) mediaPlayer = null
                    file.delete()
                }
                setOnErrorListener { mp, _, _ ->
                    runCatching { mp.release() }
                    if (mediaPlayer === mp) mediaPlayer = null
                    file.delete()
                    true
                }
                prepare()
                start()
            }
        } catch (e: Exception) {
            file.delete()
            Log.w("OpenAITTS", "MediaPlayer error: ${e.message}")
        }
    }

    private fun normalizeTextForSpeech(text: String, voiceMode: String): String {
        val longMode = voiceMode == "long"
        val uppercase = text.uppercase(Locale.getDefault())

        // Specific phrase handlers for perfect Polish grammar
        return when {
            // Sector confirmations
            uppercase == "SEKTOR PATON" || uppercase == "PATON" ->
                if (longMode) "Sektor Paton, przesyłka skierowana do wywozu" else "Sektor Paton"
            uppercase == "SEKTOR B25" || uppercase == "B25" ->
                if (longMode) "Sektor Be dwadzieścia pięć, przesyłka skierowana do wywozu" else "Sektor Be dwadzieścia pięć"
            uppercase == "SEKTOR B10" || uppercase == "B10" ->
                if (longMode) "Sektor Be dziesięć, przesyłka skierowana do wywozu" else "Sektor Be dziesięć"
            uppercase == "SEKTOR WC" || uppercase == "WC" ->
                if (longMode) "Sektor Wu Ce, przesyłka skierowana do wywozu" else "Sektor Wu Ce"

            // Status transitions
            uppercase.contains("PRZYJĘTO PRZESYŁKĘ NA STAN") || (uppercase.contains("ZOSTAJE") && uppercase.contains("PRZYJĘTO")) ->
                if (longMode) "Przyjęto przesyłkę na stan magazynowy, status zostaje" else "Przyjęto: Zostaje"
            uppercase.contains("PACZKA W OCZEKIWANIU") || uppercase.contains("WPROWADZONO W OCZEKIWANIE") || uppercase.contains("DODANO PRZESYŁKĘ W OCZEKIWANIE") ->
                if (longMode) "Przesyłka zarejestrowana na stanie wirtualnym w oczekiwaniu na przyjęcie" else "Oczekiwanie"
            uppercase.contains("PACZKA JUŻ NA STANIE") || uppercase.contains("PONOWNE SKANOWANIE") ->
                if (longMode) "Przesyłka znajduje się już na stanie fizycznym magazynu" else "Paczka na stanie"

            // Errors & Warnings
            uppercase.contains("BŁĄD FORMATU AWB") || uppercase.contains("BŁĘDNA DŁUGOŚĆ") ->
                if (longMode) "Błąd formatu listu przewozowego. Wymagany numer DHL lub FedEx" else "Błąd formatu AWB"
            uppercase.contains("BRAK PRZESYŁKI W BAZIE") || uppercase.contains("BRAK PACZKI W BAZIE") ->
                if (longMode) "Ostrzeżenie! Brak przesyłki w bazie danych magazynu" else "Brak paczki w bazie"
            uppercase.contains("WYMAGANE PRZYJĘCIE") ->
                if (longMode) "Przesyłka w stanie wirtualnym. Wymagane przeskanowanie w trybie przyjęcia" else "Wymagane przyjęcie"
            uppercase.contains("BRAK WYZNACZONEGO SEKTORA") || uppercase.contains("BRAK WYZNACZONEGO SEKTOA") || uppercase.contains("BRAK WYWOZU") ->
                if (longMode) "Przesyłka na stanie magazynowym. Brak wyznaczonego sektora wywozu" else "Brak sektora wywozu"

            // Gate / KapiKluska Global operational phrases
            uppercase.contains("ZAŁADOWANO KOMPLET") ->
                if (longMode) text else "Komplet załadowany"
            uppercase.contains("BŁĘDNY ZAŁADUNEK") || uppercase.contains("ZŁY KONTENER") ->
                if (longMode) text else "Uwaga! Błędny załadunek"
            uppercase.contains("JEDNOSTKA ZABLOKOWANA") ->
                if (longMode) "Uwaga! Jednostka zablokowana w kwarantannie" else "Jednostka zablokowana"
            uppercase.contains("ZABLOKOWANO JEDNOSTKĘ") ->
                if (longMode) text else "Zablokowano jednostkę"
            uppercase.contains("ODBLOKOWANO JEDNOSTKĘ") ->
                if (longMode) text else "Odblokowano"
            uppercase.contains("NIEZNANY KOD") ->
                if (longMode) "Nieznany kod E-Bramy" else "Nieznany kod"
            uppercase.contains("ZAMKNIĘTO WYDANIE") ->
                if (longMode) text else "Zamknięto wydanie"
            uppercase.contains("RAPORT 100 PROCENT") ->
                if (longMode) text else "Raport sto procent"
            uppercase.contains("SYNCHRONIZACJA CHMURY") ->
                if (longMode) text else "Synchronizacja gotowa"

            // Actions & Imports
            uppercase.contains("COFNIĘTO OSTATNI SKAN") || uppercase.contains("COFNIĘTO SKAN") ->
                if (longMode) "Cofnięto operację ostatniego skanowania" else "Cofnięto skan"
            uppercase.contains("ZAIMPORTOWANO") ->
                if (longMode) text.replace("przebywa", "przesyłek") else text
            uppercase.contains("ROZPOZNANO") && uppercase.contains("ZDJĘCIU") ->
                if (longMode) text else text.replace("na zdjęciu", "")
            uppercase.contains("DOSTĘP ZABLOKOWANY") ->
                if (longMode) "Dostęp zablokowany. Wymagane uprawnienia administratora systemowego" else "Brak uprawnień administratora"

            // Fallback phonetic replacements for natural speech
            else -> normalizeGenericSpeechText(text)
        }
    }

    internal fun normalizeSpeechForTest(text: String, voiceMode: String = "short"): String =
        normalizeTextForSpeech(text, voiceMode)

    private fun normalizeGenericSpeechText(text: String): String = text
        .replace("KapiKluska Global", "KapiKluska Global", ignoreCase = true)
        .replace("E-BRAMY", "e bramy", ignoreCase = true)
        .replace("E-BRAMA", "e brama", ignoreCase = true)
        .replace("KK-NST", "ka ka en es te", ignoreCase = true)
        .replace(Regex("\\bT1\\b", RegexOption.IGNORE_CASE), "te jeden")
        .replace(Regex("\\bMRN\\b", RegexOption.IGNORE_CASE), "em er en")
        .replace(Regex("\\bTTS\\b", RegexOption.IGNORE_CASE), "lektor te te es")
        .replace(Regex("\\bLIVE\\b", RegexOption.IGNORE_CASE), "na żywo")
        .replace("B25", "be dwadzieścia pięć")
        .replace("B10", "be dziesięć")
        .replace("WC", "wu ce")
        .replace("ZOSTAJE", "zostaje")
        .replace("PATON", "paton")
        .replace("AWB", "ał bi")
        .replace("DHL", "de ha el")
        .replace("FEDEX", "fed eks")
        .replace("DTA", "de te a")
        .replace("TIR", "tir")
        .replace("CFS", "ce ef es")
        .replace("ADR", "a de er")
        .replace(" kg", " kilogramów", ignoreCase = true)

    fun shutdown() {
        synchronized(pendingLock) {
            pendingSpeeches.clear()
        }
        isReady = false
        mainHandler.removeCallbacksAndMessages(null)
        ioScope.cancel()
        runCatching { toneGenerator?.release() }
        toneGenerator = null
        runCatching { tts?.stop() }
        runCatching { tts?.shutdown() }
        tts = null
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
    }
}
