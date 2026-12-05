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
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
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
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh

class TextToSpeechHelper(private val context: Context) : TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    @Volatile
    private var isReady = false
    private val pendingLock = Any()
    private val pendingSpeeches = ArrayDeque<Pair<String, String>>()
    private var mediaPlayer: MediaPlayer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val audioTrackLock = Any()
    private var activeAudioTrack: AudioTrack? = null
    private var activeToneReleaseJob: Job? = null

    private var toneGenerator: ToneGenerator? = try {
        ToneGenerator(AudioManager.STREAM_MUSIC, 100)
    } catch (_: Exception) {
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

    // Pre-computed high-fidelity studio PCM audio buffers for zero-latency feedback
    private val successPcmBuffer: ShortArray by lazy { generateSuccessPcm() }
    private val duplicatePcmBuffer: ShortArray by lazy { generateDuplicatePcm() }
    private val errorPcmBuffer: ShortArray by lazy { generateErrorPcm() }
    private val completePcmBuffer: ShortArray by lazy { generateCompletePcm() }
    private val syncPcmBuffer: ShortArray by lazy { generateSyncPcm() }
    private val tapPcmBuffer: ShortArray by lazy { generateTapPcm() }

    init {
        initTtsEngine()
        // Pre-warm all PCM synthesis buffers on background IO thread so first scan has 0ms latency
        ioScope.launch {
            runCatching {
                successPcmBuffer
                duplicatePcmBuffer
                errorPcmBuffer
                completePcmBuffer
                syncPcmBuffer
                tapPcmBuffer
            }
        }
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
     * "Optic Crystal Triad" - Luksusowy, trójtonowy akord z nakładającym się pogłosem (F#6 -> B6 -> D#7).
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
     */
    fun playBeepDuplicate() {
        playPcmTone(duplicatePcmBuffer) {
            ioScope.launch {
                try {
                    toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP2, 70)
                    delay(100)
                    toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP2, 70)
                } catch (_: Exception) {
                    try { toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 60) } catch (_: Exception) {}
                }
            }
        }
    }

    /**
     * BŁĄD / BRAK W BAZIE / ODRZUCENIE
     * "Sub-Industrial Rejection Clunk" - Dwutaktowy niski ton z ciepłą saturacją (293Hz/207Hz -> 90Hz).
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
     * "Emerald Resolution Quad" - Czterotonowy akord harmoniczny z nakładającym się wybrzmieniem.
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
     * "Soft Telemetry Ping" - Przestrzenny dwutonowy impuls potwierdzenia chmury.
     */
    fun playBeepSync() {
        playPcmTone(syncPcmBuffer) {
            try {
                toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 70)
            } catch (_: Exception) {}
        }
    }

    /**
     * MIKRO-KLIK TAKTYCZNY UI (Zmiana zakładki / przełączniki / akcje HUD)
     * "Precision Glass Tick" - Ultra-krótki (32ms) impuls o wysokiej czystości bez nachodzenia na skany.
     */
    fun playBeepTap() {
        playPcmTone(tapPcmBuffer, allowOverrideByPrevious = false) {
            try {
                toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 28)
            } catch (_: Exception) {}
        }
    }

    private fun releaseActiveAudioTrackLocked() {
        activeToneReleaseJob?.cancel()
        activeToneReleaseJob = null
        activeAudioTrack?.let { prev ->
            runCatching { prev.pause() }
            runCatching { prev.flush() }
            runCatching { prev.stop() }
            runCatching { prev.release() }
        }
        activeAudioTrack = null
    }

    private fun playPcmTone(
        samples: ShortArray,
        allowOverrideByPrevious: Boolean = true,
        fallback: () -> Unit
    ) {
        ioScope.launch {
            var played = false
            var createdTrack: AudioTrack? = null
            try {
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(samples.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                createdTrack = track
                track.write(samples, 0, samples.size)

                val durationMs = (samples.size.toDouble() / SAMPLE_RATE * 1000.0).toLong() + 45L
                synchronized(audioTrackLock) {
                    if (!allowOverrideByPrevious && activeAudioTrack != null) {
                        // Do not cut off an important scan/error chime with a tiny UI tap
                        runCatching { track.release() }
                        createdTrack = null
                        played = true
                        return@synchronized
                    }
                    releaseActiveAudioTrackLocked()
                    activeAudioTrack = track
                    track.play()
                    played = true
                    activeToneReleaseJob = ioScope.launch {
                        delay(durationMs)
                        synchronized(audioTrackLock) {
                            if (activeAudioTrack === track) {
                                releaseActiveAudioTrackLocked()
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                createdTrack?.let { runCatching { it.release() } }
                Log.w("AudioEngine", "AudioTrack play failed, fallback triggered: ${e.message}")
            }

            if (!played) {
                fallback()
            }
        }
    }

    private fun softMaster(rawSample: Double, edgeFade: Double, gain: Double): Short {
        val shaped = tanh(rawSample * 1.15) / TANH_NORM
        val scaled = (shaped * edgeFade).coerceIn(-1.0, 1.0) * Short.MAX_VALUE * gain
        return scaled.toInt().toShort()
    }

    private fun raisedCosineEdgeFade(index: Int, totalSamples: Int, fadeInSamples: Int, fadeOutSamples: Int): Double =
        when {
            index < fadeInSamples -> 0.5 * (1.0 - cos(PI * index / fadeInSamples))
            index > totalSamples - fadeOutSamples -> {
                val rem = (totalSamples - index).coerceAtLeast(0)
                0.5 * (1.0 - cos(PI * rem / fadeOutSamples))
            }
            else -> 1.0
        }

    // 1. Studio Synthesizer: Optic Crystal Triad with overlapping harmonic shimmer
    private fun generateSuccessPcm(): ShortArray {
        val totalDurationMs = 175
        val totalSamples = SAMPLE_RATE * totalDurationMs / 1000
        val buffer = ShortArray(totalSamples)
        val notes = doubleArrayOf(1479.98, 1975.53, 2489.02) // F#6, B6, D#7
        val onsets = intArrayOf(0, (SAMPLE_RATE * 0.036).toInt(), (SAMPLE_RATE * 0.072).toInt())
        val attackSamples = (SAMPLE_RATE * 0.004).toInt()
        val fadeIn = (SAMPLE_RATE * 0.003).toInt()
        val fadeOut = (SAMPLE_RATE * 0.012).toInt()

        for (i in 0 until totalSamples) {
            var mix = 0.0
            for (n in notes.indices) {
                val onset = onsets[n]
                if (i >= onset) {
                    val localSamples = i - onset
                    val localT = localSamples.toDouble() / SAMPLE_RATE
                    val decay = if (n == notes.lastIndex) 13.0 else 18.0
                    val env = minOf(1.0, localSamples.toDouble() / attackSamples) * exp(-localT * decay)
                    val freq = notes[n]
                    val voice = 0.72 * sin(2.0 * PI * freq * localT) +
                        0.20 * sin(2.0 * PI * freq * 2.0 * localT) +
                        (if (n == notes.lastIndex) 0.12 * sin(2.0 * PI * 2959.96 * localT) else 0.0)
                    mix += voice * env * (if (n == notes.lastIndex) 0.90 else 0.65)
                }
            }
            val edgeFade = raisedCosineEdgeFade(i, totalSamples, fadeIn, fadeOut)
            buffer[i] = softMaster(mix * 0.68, edgeFade, 0.90)
        }
        return buffer
    }

    // 2. Studio Synthesizer: Radar Double-Chirp Alert (1318Hz -> 1046Hz pitch drop x2)
    private fun generateDuplicatePcm(): ShortArray {
        val totalDurationMs = 190
        val totalSamples = SAMPLE_RATE * totalDurationMs / 1000
        val buffer = ShortArray(totalSamples)

        val pulse1End = (SAMPLE_RATE * 0.056).toInt()
        val pauseEnd = (SAMPLE_RATE * 0.098).toInt()
        val attack = SAMPLE_RATE * 0.004
        val fadeIn = (SAMPLE_RATE * 0.003).toInt()
        val fadeOut = (SAMPLE_RATE * 0.008).toInt()

        for (i in 0 until totalSamples) {
            val sampleVal: Double = when {
                i < pulse1End -> {
                    val progress = i.toDouble() / pulse1End
                    val freq = 1318.5 - (272.0 * progress)
                    val localT = i.toDouble() / SAMPLE_RATE
                    val env = minOf(1.0, i / attack) * (1.0 - progress * 0.42)
                    (0.82 * sin(2.0 * PI * freq * localT) + 0.18 * sin(2.0 * PI * freq * 2.0 * localT)) * env
                }
                i < pauseEnd -> 0.0
                else -> {
                    val remain = (totalSamples - pauseEnd).coerceAtLeast(1)
                    val localSamples = i - pauseEnd
                    val progress = localSamples.toDouble() / remain
                    val freq = 1318.5 - (272.0 * progress)
                    val localT = localSamples.toDouble() / SAMPLE_RATE
                    val env = minOf(1.0, localSamples / attack) * (1.0 - progress)
                    (0.80 * sin(2.0 * PI * freq * localT) + 0.22 * sin(2.0 * PI * freq * 2.0 * localT)) * env
                }
            }
            val edgeFade = raisedCosineEdgeFade(i, totalSamples, fadeIn, fadeOut)
            buffer[i] = softMaster(sampleVal, edgeFade, 0.90)
        }
        return buffer
    }

    // 3. Studio Synthesizer: Sub-Industrial Rejection Clunk (293Hz/207Hz tritone dissonance -> 90Hz sub-bass)
    private fun generateErrorPcm(): ShortArray {
        val totalDurationMs = 240
        val totalSamples = SAMPLE_RATE * totalDurationMs / 1000
        val buffer = ShortArray(totalSamples)

        val splitPoint = (SAMPLE_RATE * 0.082).toInt()
        val attack = SAMPLE_RATE * 0.005
        val fadeIn = (SAMPLE_RATE * 0.003).toInt()
        val fadeOut = (SAMPLE_RATE * 0.010).toInt()

        for (i in 0 until totalSamples) {
            val sampleVal: Double = if (i < splitPoint) {
                val localT = i.toDouble() / SAMPLE_RATE
                val progress = i.toDouble() / splitPoint
                val env = minOf(1.0, i / attack) * (1.0 - progress * 0.30)
                val tone1 = 0.54 * sin(2.0 * PI * 293.66 * localT)
                val tone2 = 0.44 * sin(2.0 * PI * 207.65 * localT)
                val harmonic = 0.18 * sin(2.0 * PI * 587.33 * localT)
                (tone1 + tone2 + harmonic) * env
            } else {
                val remain = (totalSamples - splitPoint).coerceAtLeast(1)
                val localSamples = i - splitPoint
                val progress = localSamples.toDouble() / remain
                val localT = localSamples.toDouble() / SAMPLE_RATE
                val freq = 185.0 - (95.0 * progress)
                val env = minOf(1.0, localSamples / attack) * (1.0 - progress)
                val subBass = 0.68 * sin(2.0 * PI * freq * localT)
                val satHarmonic = 0.28 * sin(2.0 * PI * freq * 2.0 * localT)
                (subBass + satHarmonic) * env
            }
            val edgeFade = raisedCosineEdgeFade(i, totalSamples, fadeIn, fadeOut)
            buffer[i] = softMaster(sampleVal, edgeFade, 0.90)
        }
        return buffer
    }

    // 4. Studio Synthesizer: Emerald Resolution Quad (F#6 -> A#6 -> C#7 -> F#7) with lush overlapping sustain
    private fun generateCompletePcm(): ShortArray {
        val totalDurationMs = 280
        val totalSamples = SAMPLE_RATE * totalDurationMs / 1000
        val buffer = ShortArray(totalSamples)
        val notes = doubleArrayOf(1479.98, 1864.66, 2217.46, 2959.96)
        val stepSamples = (SAMPLE_RATE * 0.052).toInt()
        val attack = SAMPLE_RATE * 0.004
        val fadeIn = (SAMPLE_RATE * 0.003).toInt()
        val fadeOut = (SAMPLE_RATE * 0.016).toInt()

        for (i in 0 until totalSamples) {
            var mix = 0.0
            for (n in notes.indices) {
                val onset = n * stepSamples
                if (i >= onset) {
                    val localSamples = i - onset
                    val localT = localSamples.toDouble() / SAMPLE_RATE
                    val decay = if (n == notes.lastIndex) 9.5 else 15.0
                    val env = minOf(1.0, localSamples / attack) * exp(-localT * decay)
                    val freq = notes[n]
                    val voice = 0.78 * sin(2.0 * PI * freq * localT) + 0.22 * sin(2.0 * PI * freq * 2.0 * localT)
                    mix += voice * env * (if (n == notes.lastIndex) 0.92 else 0.62)
                }
            }
            val edgeFade = raisedCosineEdgeFade(i, totalSamples, fadeIn, fadeOut)
            buffer[i] = softMaster(mix * 0.62, edgeFade, 0.90)
        }
        return buffer
    }

    // 5. Studio Synthesizer: Soft Telemetry Cloud Sync Ping (D6 -> A6 with overlapping bloom)
    private fun generateSyncPcm(): ShortArray {
        val totalDurationMs = 140
        val totalSamples = SAMPLE_RATE * totalDurationMs / 1000
        val buffer = ShortArray(totalSamples)
        val onset2 = (SAMPLE_RATE * 0.048).toInt()
        val attack = SAMPLE_RATE * 0.004
        val fadeIn = (SAMPLE_RATE * 0.003).toInt()
        val fadeOut = (SAMPLE_RATE * 0.010).toInt()

        for (i in 0 until totalSamples) {
            val t1 = i.toDouble() / SAMPLE_RATE
            var mix = (0.85 * sin(2.0 * PI * 1174.66 * t1) + 0.15 * sin(2.0 * PI * 2349.32 * t1)) *
                minOf(1.0, i / attack) * exp(-t1 * 18.0) * 0.7
            if (i >= onset2) {
                val ls2 = i - onset2
                val t2 = ls2.toDouble() / SAMPLE_RATE
                mix += (0.84 * sin(2.0 * PI * 1760.0 * t2) + 0.16 * sin(2.0 * PI * 3520.0 * t2)) *
                    minOf(1.0, ls2 / attack) * exp(-t2 * 14.0) * 0.85
            }
            val edgeFade = raisedCosineEdgeFade(i, totalSamples, fadeIn, fadeOut)
            buffer[i] = softMaster(mix * 0.75, edgeFade, 0.82)
        }
        return buffer
    }

    // 6. Studio Synthesizer: Precision Tactile UI Micro-Tick (32ms crisp crystal tick)
    private fun generateTapPcm(): ShortArray {
        val totalDurationMs = 32
        val totalSamples = SAMPLE_RATE * totalDurationMs / 1000
        val buffer = ShortArray(totalSamples)
        val fadeIn = (SAMPLE_RATE * 0.002).toInt()
        val fadeOut = (SAMPLE_RATE * 0.008).toInt()

        for (i in 0 until totalSamples) {
            val progress = i.toDouble() / totalSamples
            val localT = i.toDouble() / SAMPLE_RATE
            val freq = 1880.0 + (620.0 * progress)
            val env = exp(-localT * 68.0)
            val sample = (0.82 * sin(2.0 * PI * freq * localT) + 0.18 * sin(2.0 * PI * freq * 1.5 * localT)) * env
            val edgeFade = raisedCosineEdgeFade(i, totalSamples, fadeIn, fadeOut)
            buffer[i] = softMaster(sample, edgeFade, 0.42)
        }
        return buffer
    }

    internal fun synthesizedWaveformsForTest(): Map<String, ShortArray> = mapOf(
        "SUCCESS" to successPcmBuffer,
        "DUPLICATE" to duplicatePcmBuffer,
        "ERROR" to errorPcmBuffer,
        "COMPLETE" to completePcmBuffer,
        "SYNC" to syncPcmBuffer,
        "TAP" to tapPcmBuffer
    )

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

        return when {
            uppercase == "SEKTOR PATON" || uppercase == "PATON" ->
                if (longMode) "Sektor Paton, przesyłka skierowana do wywozu" else "Sektor Paton"
            uppercase == "SEKTOR B25" || uppercase == "B25" ->
                if (longMode) "Sektor Be dwadzieścia pięć, przesyłka skierowana do wywozu" else "Sektor Be dwadzieścia pięć"
            uppercase == "SEKTOR B10" || uppercase == "B10" ->
                if (longMode) "Sektor Be dziesięć, przesyłka skierowana do wywozu" else "Sektor Be dziesięć"
            uppercase == "SEKTOR WC" || uppercase == "WC" ->
                if (longMode) "Sektor Wu Ce, przesyłka skierowana do wywozu" else "Sektor Wu Ce"

            uppercase.contains("PRZYJĘTO PRZESYŁKĘ NA STAN") || (uppercase.contains("ZOSTAJE") && uppercase.contains("PRZYJĘTO")) ->
                if (longMode) "Przyjęto przesyłkę na stan magazynowy, status zostaje" else "Przyjęto: Zostaje"
            uppercase.contains("PACZKA W OCZEKIWANIU") || uppercase.contains("WPROWADZONO W OCZEKIWANIE") || uppercase.contains("DODANO PRZESYŁKĘ W OCZEKIWANIE") ->
                if (longMode) "Przesyłka zarejestrowana na stanie wirtualnym w oczekiwaniu na przyjęcie" else "Oczekiwanie"
            uppercase.contains("PACZKA JUŻ NA STANIE") || uppercase.contains("PONOWNE SKANOWANIE") ->
                if (longMode) "Przesyłka znajduje się już na stanie fizycznym magazynu" else "Paczka na stanie"

            uppercase.contains("BŁĄD FORMATU AWB") || uppercase.contains("BŁĘDNA DŁUGOŚĆ") ->
                if (longMode) "Błąd formatu listu przewozowego. Wymagany numer DHL lub FedEx" else "Błąd formatu AWB"
            uppercase.contains("BRAK PRZESYŁKI W BAZIE") || uppercase.contains("BRAK PACZKI W BAZIE") ->
                if (longMode) "Ostrzeżenie! Brak przesyłki w bazie danych magazynu" else "Brak paczki w bazie"
            uppercase.contains("WYMAGANE PRZYJĘCIE") ->
                if (longMode) "Przesyłka w stanie wirtualnym. Wymagane przeskanowanie w trybie przyjęcia" else "Wymagane przyjęcie"
            uppercase.contains("BRAK WYZNACZONEGO SEKTORA") || uppercase.contains("BRAK WYZNACZONEGO SEKTOA") || uppercase.contains("BRAK WYWOZU") ->
                if (longMode) "Przesyłka na stanie magazynowym. Brak wyznaczonego sektora wywozu" else "Brak sektora wywozu"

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

            uppercase.contains("COFNIĘTO OSTATNI SKAN") || uppercase.contains("COFNIĘTO SKAN") ->
                if (longMode) "Cofnięto operację ostatniego skanowania" else "Cofnięto skan"
            uppercase.contains("ZAIMPORTOWANO") ->
                if (longMode) text.replace("przebywa", "przesyłek") else text
            uppercase.contains("ROZPOZNANO") && uppercase.contains("ZDJĘCIU") ->
                if (longMode) text else text.replace("na zdjęciu", "")
            uppercase.contains("DOSTĘP ZABLOKOWANY") ->
                if (longMode) "Dostęp zablokowany. Wymagane uprawnienia administratora systemowego" else "Brak uprawnień administratora"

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
        synchronized(audioTrackLock) {
            releaseActiveAudioTrackLocked()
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

    private companion object {
        const val SAMPLE_RATE = 44100
        val TANH_NORM = tanh(1.15)
    }
}
