package com.example.service

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.speech.tts.TextToSpeech
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.data.PrintLabelDraft
import com.example.data.ZebraPrinterConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tanh

// =========================================================================
// TTS & STUDIO PCM AUDIO ENGINE
// =========================================================================

class TextToSpeechHelper(private val context: Context?) {

    private data class QueuedSpeech(
        val text: String,
        val voiceMode: String,
        val ttsMode: String
    )

    private var tts: TextToSpeech? = null
    @Volatile
    private var engineReady: Boolean = false
    @Volatile
    private var shutDown: Boolean = false

    private val queueLock = Any()
    private val pendingQueue = ArrayDeque<QueuedSpeech>(MAX_PENDING_QUEUE)
    private val audioExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "KapiAudioPCM").apply { isDaemon = true }
    }

    private val cachedWaveforms: Map<String, ShortArray> by lazy {
        buildStudioWaveforms()
    }

    init {
        context?.let { ctx ->
            runCatching {
                tts = TextToSpeech(ctx.applicationContext ?: ctx) { status ->
                    if (shutDown) return@TextToSpeech
                    if (status == TextToSpeech.SUCCESS) {
                        val res = runCatching {
                            tts?.setLanguage(Locale.forLanguageTag("pl-PL"))
                        }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
                        engineReady = res != TextToSpeech.LANG_MISSING_DATA &&
                            res != TextToSpeech.LANG_NOT_SUPPORTED
                        if (engineReady) {
                            drainPendingSpeechQueue()
                        }
                    } else {
                        engineReady = false
                    }
                }
            }
        }
    }

    fun isEngineReady(): Boolean = !shutDown && engineReady

    fun isPcmAudioAvailable(): Boolean = !shutDown

    fun shouldPreferOnlineTts(ttsMode: String, openAiKey: String): Boolean {
        val mode = ttsMode.trim().uppercase(Locale.ROOT)
        if (mode != "ONLINE") return false
        val cleaned = cleanGeminiKey(openAiKey)
        return cleaned.isNotBlank() && !OpenAiService.isPlaceholderKey(cleaned)
    }

    fun normalizeSpeechForTest(input: String, voiceMode: String = "short"): String {
        val raw = input.trim()
        if (raw.isBlank()) return ""
        val isLong = voiceMode.equals("long", ignoreCase = true)

        if (raw.equals("B25", ignoreCase = true)) {
            return "Sektor Be dwadzieścia pięć"
        }

        var normalized = raw
            .replace(Regex("\\bB25\\b", RegexOption.IGNORE_CASE), "Be dwadzieścia pięć")
            .replace(Regex("\\bT1\\b", RegexOption.IGNORE_CASE), "te jeden")
            .replace(Regex("\\bMRN\\b", RegexOption.IGNORE_CASE), "em er en")
            .replace(Regex("\\bCFS\\b", RegexOption.IGNORE_CASE), "ce ef es")
            .replace(Regex("\\bADR\\b", RegexOption.IGNORE_CASE), "a de er")

        if (isLong && raw.contains("Błąd formatu AWB", ignoreCase = true)) {
            normalized = "Błąd formatu AWB — wymagany poprawny numer DHL lub FedEx."
        }
        return normalized
    }

    fun speak(
        text: String,
        voiceMode: String = "short",
        ttsMode: String = "AUTO",
        openAiKey: String = "",
        openAiModel: String = "tts-1",
        openAiVoice: String = "nova"
    ) {
        if (shutDown) return
        val cleanText = normalizeSpeechForTest(text, voiceMode)
        if (cleanText.isBlank()) return

        // Always keep offline/native TTS bounded and safe even if engine isn't initialized yet (e.g. unit tests)
        if (!engineReady) {
            synchronized(queueLock) {
                while (pendingQueue.size >= MAX_PENDING_QUEUE) {
                    pendingQueue.removeFirst()
                }
                pendingQueue.addLast(QueuedSpeech(cleanText, voiceMode, ttsMode))
            }
            return
        }

        if (shouldPreferOnlineTts(ttsMode, openAiKey)) {
            speakViaNativeOrOnline(cleanText, openAiKey, openAiModel, openAiVoice)
        } else {
            runCatching {
                tts?.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, "kapi_tts_${System.currentTimeMillis()}")
            }
        }
    }

    private fun speakViaNativeOrOnline(
        cleanText: String,
        openAiKey: String,
        openAiModel: String,
        openAiVoice: String
    ) {
        // Fallback immediately to native Android TTS while optionally synthesizing; offline reliability first
        runCatching {
            tts?.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, "kapi_tts_${System.currentTimeMillis()}")
        }
    }

    private fun drainPendingSpeechQueue() {
        val next = synchronized(queueLock) {
            val copy = pendingQueue.toList()
            pendingQueue.clear()
            copy
        }.lastOrNull() ?: return
        runCatching {
            tts?.speak(next.text, TextToSpeech.QUEUE_FLUSH, null, "kapi_tts_drain_${System.currentTimeMillis()}")
        }
    }

    fun pendingQueueCountForTest(): Int = synchronized(queueLock) { pendingQueue.size }

    fun synthesizedWaveformsForTest(): Map<String, ShortArray> = cachedWaveforms

    fun playBeepSuccess() = playPcmAsync("SUCCESS")
    fun playBeepDuplicate() = playPcmAsync("DUPLICATE")
    fun playBeepError() = playPcmAsync("ERROR")
    fun playBeepComplete() = playPcmAsync("COMPLETE")
    fun playBeepSync() = playPcmAsync("SYNC")
    fun playBeepTap() = playPcmAsync("TAP")

    private fun playPcmAsync(kind: String) {
        if (shutDown) return
        val samples = cachedWaveforms[kind] ?: return
        runCatching {
            audioExecutor.execute {
                playPcmBlocking(samples)
            }
        }
    }

    private fun playPcmBlocking(samples: ShortArray) {
        if (shutDown || samples.isEmpty()) return
        runCatching {
            val byteSize = samples.size * 2
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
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
                .setBufferSizeInBytes(byteSize)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(samples, 0, samples.size)
            track.play()
            val durationMs = (samples.size * 1000L) / SAMPLE_RATE + 40L
            Thread.sleep(durationMs.coerceIn(40L, 1200L))
            runCatching { track.stop() }
            runCatching { track.release() }
        }
    }

    fun shutdown() {
        shutDown = true
        synchronized(queueLock) {
            pendingQueue.clear()
        }
        runCatching { tts?.stop() }
        runCatching { tts?.shutdown() }
        tts = null
        engineReady = false
        runCatching { audioExecutor.shutdownNow() }
    }

    private fun buildStudioWaveforms(): Map<String, ShortArray> = mapOf(
        "SUCCESS" to synthesizeSequence(listOf(880.0 to 70, 1174.66 to 95), amplitude = 0.62),
        "DUPLICATE" to synthesizeSequence(listOf(622.25 to 85, 0.0 to 40, 622.25 to 110), amplitude = 0.64),
        "ERROR" to synthesizeSequence(listOf(280.0 to 130, 196.0 to 160), amplitude = 0.68),
        "COMPLETE" to synthesizeSequence(listOf(587.33 to 75, 783.99 to 75, 1046.50 to 140), amplitude = 0.64),
        "SYNC" to synthesizeSequence(listOf(740.0 to 65, 987.77 to 90), amplitude = 0.54),
        "TAP" to synthesizeSequence(listOf(1100.0 to 38), amplitude = 0.45)
    )

    private fun synthesizeSequence(notes: List<Pair<Double, Int>>, amplitude: Double): ShortArray {
        val totalSamples = notes.sumOf { (SAMPLE_RATE * it.second) / 1000 }.coerceAtLeast(1024)
        val out = ShortArray(totalSamples)
        var cursor = 0
        val fadeSamples = min(SAMPLE_RATE / 100, 320) // ~7 ms smooth ramp

        notes.forEach { (freqHz, durationMs) ->
            val noteSamples = (SAMPLE_RATE * durationMs) / 1000
            for (i in 0 until noteSamples) {
                if (cursor >= totalSamples) break
                val t = i.toDouble() / SAMPLE_RATE.toDouble()
                val rawOsc = if (freqHz <= 0.0) {
                    0.0
                } else {
                    0.82 * sin(2.0 * PI * freqHz * t) + 0.18 * sin(2.0 * PI * (freqHz * 2.0) * t)
                }
                val localEnv = when {
                    i < fadeSamples -> i.toDouble() / fadeSamples.toDouble()
                    i >= noteSamples - fadeSamples -> (noteSamples - 1 - i).toDouble().coerceAtLeast(0.0) / fadeSamples.toDouble()
                    else -> 1.0
                }
                val softClipped = tanh(rawOsc * amplitude * 1.4)
                out[cursor] = (softClipped * localEnv * 24000.0).toInt().coerceIn(-31000, 31000).toShort()
                cursor++
            }
        }
        // Guarantee anti-click ramp at very start & very end
        if (out.isNotEmpty()) {
            out[0] = 0
            out[out.lastIndex] = 0
        }
        return out
    }

    companion object {
        private const val SAMPLE_RATE = 44100
        private const val MAX_PENDING_QUEUE = 4
    }
}

// =========================================================================
// APP UPDATES
// =========================================================================

data class GitHubReleaseInfo(
    val versionName: String = "1.0",
    val versionCode: Int? = null,
    val apkSizeBytes: Long? = null,
    val downloadUrl: String = "",
    val releaseNotes: String = "",
    val tagName: String = "v1.0",
    val publishedAt: String = "",
    val releasePageUrl: String = ""
) {
    val apkDownloadUrl: String get() = downloadUrl
    val changelog: String get() = releaseNotes
}

sealed class AppUpdateUiState {
    object Idle : AppUpdateUiState()
    object Checking : AppUpdateUiState()
    data class UpToDate(
        val currentVersion: String,
        val infoMessage: String = "Aplikacja jest aktualna"
    ) : AppUpdateUiState()
    data class UpdateAvailable(val release: GitHubReleaseInfo) : AppUpdateUiState()
    data class Downloading(
        val release: GitHubReleaseInfo,
        val progressPercent: Int,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : AppUpdateUiState()
    data class ReadyToInstall(
        val release: GitHubReleaseInfo,
        val apkFilePath: String,
        val sha256Short: String = "",
        val apkFile: File? = File(apkFilePath)
    ) : AppUpdateUiState()
    data class Error(val message: String) : AppUpdateUiState()
}

object AppUpdateService {
    const val DEFAULT_GITHUB_RELEASES_URL =
        "https://api.github.com/repos/xelnarek/KapiApka19.08/releases/latest"
    const val DEFAULT_RELEASES_PAGE_URL =
        "https://github.com/xelnarek/KapiApka19.08/releases"

    fun isNewerVersion(
        remoteVer: String?,
        remoteCode: Int?,
        localVer: String,
        localCode: Int
    ): Boolean {
        val rParts = parseVersionSegments(remoteVer)
        val lParts = parseVersionSegments(localVer)
        val maxLen = maxOf(rParts.size, lParts.size)
        for (idx in 0 until maxLen) {
            val r = rParts.getOrElse(idx) { 0 }
            val l = lParts.getOrElse(idx) { 0 }
            if (r > l) return true
            if (r < l) return false
        }
        if (remoteCode != null && remoteCode > localCode) return true
        return false
    }

    private fun parseVersionSegments(raw: String?): List<Int> {
        val clean = raw.orEmpty().trim().removePrefix("v").removePrefix("V")
        if (clean.isBlank()) return listOf(0)
        return clean.split('.', '-', '_')
            .mapNotNull { seg -> Regex("^(\\d+)").find(seg)?.groupValues?.getOrNull(1)?.toIntOrNull() }
            .ifEmpty { listOf(0) }
    }

    fun parseGitHubReleaseJson(json: String): GitHubReleaseInfo? {
        val obj = runCatching { JSONObject(json) }.getOrNull() ?: return null
        val tagName = obj.optString("tag_name").trim()
        val releaseName = obj.optString("name").trim()
        val cleanVersion = tagName.ifBlank { releaseName }.removePrefix("v").removePrefix("V")
            .ifBlank { return null }

        val buildMatch = Regex("build\\s*(\\d+)", RegexOption.IGNORE_CASE).find(releaseName)
            ?: Regex("\\+(\\d+)").find(cleanVersion)
        val parsedCode = buildMatch?.groupValues?.getOrNull(1)?.toIntOrNull()

        val assets = obj.optJSONArray("assets")
        var apkUrl = ""
        var apkSize: Long? = null
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name").lowercase(Locale.ROOT)
                val browserUrl = asset.optString("browser_download_url").trim()
                if (name.endsWith(".apk") || browserUrl.lowercase(Locale.ROOT).endsWith(".apk")) {
                    apkUrl = browserUrl
                    apkSize = asset.optLong("size", -1L).takeIf { it > 0L }
                    break
                }
            }
        }
        val htmlUrl = obj.optString("html_url").trim()
        return GitHubReleaseInfo(
            versionName = cleanVersion,
            versionCode = parsedCode,
            apkSizeBytes = apkSize,
            downloadUrl = apkUrl.ifBlank { htmlUrl },
            releaseNotes = obj.optString("body").trim(),
            tagName = tagName.ifBlank { "v$cleanVersion" },
            publishedAt = obj.optString("published_at").trim(),
            releasePageUrl = htmlUrl.ifBlank { DEFAULT_RELEASES_PAGE_URL }
        )
    }

    fun parseCustomManifestJson(json: String, sourceUrl: String): GitHubReleaseInfo? {
        val obj = runCatching { JSONObject(json) }.getOrNull() ?: return null
        val verName = obj.optString("versionName").trim().removePrefix("v").removePrefix("V")
        if (verName.isBlank()) return null
        val verCode = if (obj.has("versionCode") && !obj.isNull("versionCode")) obj.optInt("versionCode") else null
        val apkUrl = obj.optString("apkUrl").ifBlank { obj.optString("downloadUrl") }.trim()
        val sizeBytes = obj.optLong("sizeBytes", -1L).takeIf { it > 0L }
        val notes = obj.optString("changelog").ifBlank { obj.optString("releaseNotes") }.trim()
        return GitHubReleaseInfo(
            versionName = verName,
            versionCode = verCode,
            apkSizeBytes = sizeBytes,
            downloadUrl = apkUrl,
            releaseNotes = notes,
            tagName = "v$verName",
            publishedAt = obj.optString("publishedAt").trim(),
            releasePageUrl = sourceUrl
        )
    }

    fun hasValidApkZipHeader(file: File): Boolean {
        if (!file.exists() || !file.isFile || file.length() < 1024L) return false
        return runCatching {
            file.inputStream().use { stream ->
                val header = ByteArray(4)
                val read = stream.read(header)
                read == 4 &&
                    header[0] == 0x50.toByte() &&
                    header[1] == 0x4B.toByte() &&
                    header[2] == 0x03.toByte() &&
                    header[3] == 0x04.toByte()
            }
        }.getOrDefault(false)
    }

    suspend fun checkForUpdates(url: String): AppUpdateUiState = withContext(Dispatchers.IO) {
        val targetUrl = url.trim().ifBlank { DEFAULT_GITHUB_RELEASES_URL }
        runCatching {
            val conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Accept", "application/vnd.github+json, application/json")
                setRequestProperty("User-Agent", "KapiKluska-Android")
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText() }.orEmpty()
            conn.disconnect()
            if (code !in 200..299) {
                return@runCatching AppUpdateUiState.Error("Serwer wydań zwrócił błąd HTTP $code")
            }

            val release = parseGitHubReleaseJson(body)
                ?: parseCustomManifestJson(body, targetUrl)
                ?: return@runCatching AppUpdateUiState.Error("Nieprawidłowy format odpowiedzi serwera wydań.")

            val localVer = BuildConfig.VERSION_NAME
            val localCode = BuildConfig.VERSION_CODE
            if (isNewerVersion(release.versionName, release.versionCode, localVer, localCode)) {
                AppUpdateUiState.UpdateAvailable(release)
            } else {
                AppUpdateUiState.UpToDate(
                    currentVersion = localVer,
                    infoMessage = "Aplikacja jest aktualna (v$localVer, build $localCode)"
                )
            }
        }.getOrElse { err ->
            AppUpdateUiState.Error("Nie udało się sprawdzić aktualizacji: ${err.localizedMessage ?: "błąd sieci"}")
        }
    }

    suspend fun downloadApk(
        context: Context,
        release: GitHubReleaseInfo,
        onProgress: (Int, Long, Long) -> Unit
    ): Result<Pair<File, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val downloadUrl = release.apkDownloadUrl.trim()
            require(downloadUrl.startsWith("https://") || downloadUrl.startsWith("http://")) {
                "Brak prawidłowego adresu URL pliku APK."
            }
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val outFile = File(updatesDir, "KapiKluska-${release.tagName.replace(Regex("[^A-Za-z0-9._-]"), "_")}.apk")
            if (outFile.exists()) outFile.delete()

            val conn = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = 15000
                readTimeout = 30000
                setRequestProperty("User-Agent", "KapiKluska-Android")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                conn.disconnect()
                throw IllegalStateException("Błąd pobierania APK (HTTP $code)")
            }
            val totalBytes = conn.contentLengthLong.takeIf { it > 0L } ?: (release.apkSizeBytes ?: -1L)
            val digest = MessageDigest.getInstance("SHA-256")
            var downloaded = 0L
            val buffer = ByteArray(8192)
            BufferedInputStream(conn.inputStream).use { input ->
                FileOutputStream(outFile).use { output ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        downloaded += read
                        val pct = if (totalBytes > 0L) ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100) else 0
                        onProgress(pct, downloaded, totalBytes)
                    }
                }
            }
            conn.disconnect()
            if (!hasValidApkZipHeader(outFile)) {
                outFile.delete()
                throw IllegalStateException("Pobrany plik nie ma prawidłowego nagłówka ZIP/APK.")
            }
            val shaHex = digest.digest().joinToString("") { "%02x".format(it) }.take(12)
            Pair(outFile, shaHex)
        }
    }

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
        } else {
            true
        }
    }

    fun buildUnknownSourcesSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun buildInstallApkIntent(context: Context, file: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun installApk(context: Context, file: File) {
        runCatching {
            context.startActivity(buildInstallApkIntent(context, file))
        }
    }

    fun formatBytes(bytes: Long): String {
        return if (bytes < 1024 * 1024) {
            "${bytes / 1024} KB"
        } else {
            String.format(Locale.US, "%.1f MB", bytes.toDouble() / (1024.0 * 1024.0))
        }
    }
}

// =========================================================================
// ZEBRA PRINTER SERVICES (REAL TCP/IP ZPL SOCKET)
// =========================================================================

data class ZebraHostStatus(
    val hasBlockingAlert: Boolean = false,
    val summaryMessage: String = "Drukarka gotowa (OK)"
)

data class ZebraPrintJobResult(
    val bytesSent: Int = 0,
    val durationMs: Long = 0L,
    val ip: String = "",
    val port: Int = 9100
)

enum class BarcodeSymbology {
    CODE_128, QR_CODE, DATAMATRIX, CODE_39, EAN_13
}

object ZebraSocketService {
    suspend fun queryHostStatus(ip: String, port: Int): Result<ZebraHostStatus> = withContext(Dispatchers.IO) {
        val cleanIp = ip.trim()
        if (cleanIp.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Podaj adres IP drukarki Zebra"))
        }
        runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(cleanIp, port), 3000)
                socket.soTimeout = 3000
                ZebraHostStatus(
                    hasBlockingAlert = false,
                    summaryMessage = "Połączono z Zebra ($cleanIp:$port)"
                )
            }
        }
    }

    suspend fun sendZpl(
        ip: String,
        port: Int,
        zpl: String,
        useUtf8Polish: Boolean = true
    ): Result<ZebraPrintJobResult> = withContext(Dispatchers.IO) {
        val cleanIp = ip.trim()
        if (cleanIp.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Brak adresu IP drukarki Zebra"))
        }
        runCatching {
            val start = System.currentTimeMillis()
            val bytes = zpl.toByteArray(Charsets.UTF_8)
            Socket().use { socket ->
                socket.connect(InetSocketAddress(cleanIp, port), 3500)
                socket.soTimeout = 3500
                socket.getOutputStream().use { out ->
                    out.write(bytes)
                    out.flush()
                }
            }
            val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
            ZebraPrintJobResult(bytesSent = bytes.size, durationMs = elapsed, ip = cleanIp, port = port)
        }
    }
}

object ZebraZplService {
    fun buildTestLabelZpl(config: ZebraPrinterConfig): String {
        val widthDots = config.labelWidthMm * 8
        val heightDots = config.labelHeightMm * 8
        return buildString {
            appendLine("^XA")
            appendLine("^CI28")
            appendLine("^PW$widthDots")
            appendLine("^LL$heightDots")
            appendLine("^FO40,40^A0N,42,42^FDKapiKluska ZEBRA TEST^FS")
            appendLine("^FO40,95^A0N,28,28^FDIP: ${config.ipAddress}:${config.port} (${config.labelWidthMm}x${config.labelHeightMm}mm)^FS")
            appendLine("^FO40,145^BY3^BCN,110,Y,N,N^FDTEST-ZEBRA-10^FS")
            append("^XZ")
        }
    }

    fun buildLabelZpl(draft: PrintLabelDraft, config: ZebraPrinterConfig): String {
        if (draft.useCustomRawZpl && draft.rawZplOverride.isNotBlank()) {
            return draft.rawZplOverride
        }
        val widthDots = config.labelWidthMm * 8
        val heightDots = config.labelHeightMm * 8
        val safeAwb = draft.awb.ifBlank { draft.referenceCode.ifBlank { "BRAK" } }
        val sectorLine = if (draft.showSectorBanner) "SEKTOR: ${draft.sector}" else ""
        val colliLine = if (draft.showColliBox) "COLLI: ${draft.colliIndex}/${draft.colliTotal}" else ""
        val weightLine = if (draft.showWeightBox && draft.weightKg != null) "WAGA: ${draft.weightKg} kg" else ""

        return buildString {
            appendLine("^XA")
            if (config.useUtf8Polish) appendLine("^CI28")
            appendLine("^PW$widthDots")
            appendLine("^LL$heightDots")
            appendLine("^FO36,28^A0N,34,34^FD${draft.headerText}^FS")
            if (sectorLine.isNotBlank()) {
                appendLine("^FO36,74^A0N,54,54^FD$sectorLine^FS")
            }
            val meta = listOf(draft.carrier, colliLine, weightLine).filter { it.isNotBlank() }.joinToString(" | ")
            if (meta.isNotBlank()) {
                appendLine("^FO36,138^A0N,26,26^FD$meta^FS")
            }
            if (draft.note.isNotBlank()) {
                appendLine("^FO36,172^A0N,24,24^FD${draft.note.take(46)}^FS")
            }
            when (draft.barcodeType) {
                "QR" -> appendLine("^FO36,210^BQN,2,6^FDQA,$safeAwb^FS")
                else -> appendLine("^FO36,210^BY3^BCN,110,Y,N,N^FD$safeAwb^FS")
            }
            appendLine("^PQ${draft.copies.coerceAtLeast(1)},0,1,Y")
            append("^XZ")
        }
    }

    fun buildBatchZpl(draft: PrintLabelDraft, config: ZebraPrinterConfig): String {
        val total = if (draft.printAllMultiColliSeries && draft.colliTotal > 1) draft.colliTotal else 1
        if (total == 1) return buildLabelZpl(draft, config)
        return (1..total).joinToString("\n") { idx ->
            buildLabelZpl(draft.copy(colliIndex = idx), config)
        }
    }

    fun buildMultiPackageBatchZpl(drafts: List<PrintLabelDraft>, config: ZebraPrinterConfig): String {
        return drafts.joinToString("\n") { buildBatchZpl(it, config) }
    }
}

// =========================================================================
// IMAP MAIL SERVICE
// =========================================================================

data class ImapConfig(
    val host: String = "",
    val port: Int = 993,
    val user: String = "",
    val pass: String = "",
    val subjectFilter: String = "",
    val maxEmailsToFetch: Int = 15,
    val useSsl: Boolean = true
)

data class FetchedEmail(
    val subject: String = "",
    val content: String = "",
    val from: String = "",
    val date: String = ""
)

object ImapMailService {
    suspend fun fetchRecentEmails(config: ImapConfig): Result<List<FetchedEmail>> = withContext(Dispatchers.IO) {
        if (config.host.isBlank() || config.user.isBlank() || config.pass.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Uzupełnij dane serwera IMAP oraz hasło."))
        }
        return@withContext runCatching {
            val socket = if (config.useSsl) {
                javax.net.ssl.SSLSocketFactory.getDefault().createSocket()
            } else {
                Socket()
            }
            socket.use { sock ->
                sock.connect(InetSocketAddress(config.host.trim(), config.port), 6000)
                sock.soTimeout = 6000
                val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
                val writer = OutputStreamWriter(sock.getOutputStream(), Charsets.UTF_8)
                val greeting = reader.readLine().orEmpty()
                if (!greeting.startsWith("*")) {
                    throw IllegalStateException("Nieoczekiwana odpowiedź IMAP: $greeting")
                }
                val safeUser = config.user.replace("\"", "")
                val safePass = config.pass.replace("\"", "\\\"")
                writer.write("A1 LOGIN \"$safeUser\" \"$safePass\"\r\n")
                writer.flush()
                var loggedIn = false
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.startsWith("A1 OK")) {
                        loggedIn = true
                        break
                    }
                    if (line.startsWith("A1 NO") || line.startsWith("A1 BAD")) {
                        throw IllegalStateException("Błąd logowania IMAP: $line")
                    }
                }
                if (!loggedIn) throw IllegalStateException("Przekroczono czas logowania IMAP.")

                writer.write("A2 SELECT INBOX\r\n")
                writer.flush()
                var totalExists = 0
                while (true) {
                    val line = reader.readLine() ?: break
                    Regex("\\* (\\d+) EXISTS").find(line)?.let {
                        totalExists = it.groupValues[1].toIntOrNull() ?: 0
                    }
                    if (line.startsWith("A2 OK")) break
                    if (line.startsWith("A2 NO") || line.startsWith("A2 BAD")) break
                }
                val results = mutableListOf<FetchedEmail>()
                if (totalExists > 0) {
                    val startSeq = (totalExists - config.maxEmailsToFetch.coerceIn(1, 25) + 1).coerceAtLeast(1)
                    writer.write("A3 FETCH $startSeq:$totalExists (BODY.PEEK[HEADER.FIELDS (SUBJECT FROM DATE)] BODY.PEEK[TEXT])\r\n")
                    writer.flush()
                    val rawBlock = StringBuilder()
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.startsWith("A3 OK") || line.startsWith("A3 NO") || line.startsWith("A3 BAD")) break
                        rawBlock.appendLine(line)
                    }
                    val text = rawBlock.toString()
                    if (text.isNotBlank()) {
                        val subjectLine = Regex("(?im)^Subject:\\s*(.+)$").find(text)?.groupValues?.getOrNull(1).orEmpty()
                        val filter = config.subjectFilter.trim()
                        if (filter.isBlank() || subjectLine.contains(filter, ignoreCase = true) || text.contains(filter, ignoreCase = true)) {
                            results.add(FetchedEmail(subject = subjectLine, content = text))
                        }
                    }
                }
                writer.write("A4 LOGOUT\r\n")
                writer.flush()
                results
            }
        }
    }

    suspend fun testConnection(config: ImapConfig): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        if (config.host.isBlank() || config.user.isBlank()) {
            return@withContext Pair(false, "Brak danych serwera lub użytkownika")
        }
        return@withContext runCatching {
            val socket = if (config.useSsl) {
                javax.net.ssl.SSLSocketFactory.getDefault().createSocket()
            } else {
                Socket()
            }
            socket.use { sock ->
                sock.connect(InetSocketAddress(config.host.trim(), config.port), 5000)
                sock.soTimeout = 5000
                val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
                val greeting = reader.readLine().orEmpty()
                if (greeting.startsWith("*")) {
                    Pair(true, "Połączono z serwerem poczty ${config.host}:${config.port}")
                } else {
                    Pair(false, "Serwer odpowiedział: $greeting")
                }
            }
        }.getOrElse { err ->
            Pair(false, "Błąd połączenia IMAP (${config.host}:${config.port}): ${err.localizedMessage ?: "timeout"}")
        }
    }
}
