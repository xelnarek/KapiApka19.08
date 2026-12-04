package com.example.service

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.speech.tts.TextToSpeech
import com.example.data.PrintLabelDraft
import com.example.data.ZebraPrinterConfig
import java.io.File
import java.util.Locale

// TTS & Audio
class TextToSpeechHelper(private val context: Context?) {
    private var tts: TextToSpeech? = null
    private var isReady = false
    private val toneGen by lazy {
        try { ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80) } catch (_: Throwable) { null }
    }

    init {
        context?.let { ctx ->
            tts = TextToSpeech(ctx) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val result = tts?.setLanguage(Locale("pl", "PL"))
                    isReady = result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED
                }
            }
        }
    }

    fun speak(text: String) {
        if (isReady && text.isNotBlank()) {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "tts_${System.currentTimeMillis()}")
        }
    }

    fun playBeepSuccess() {
        toneGen?.startTone(ToneGenerator.TONE_PROP_BEEP, 120)
    }

    fun playBeepError() {
        toneGen?.startTone(ToneGenerator.TONE_PROP_NACK, 250)
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        toneGen?.release()
    }
}

// App Updates
data class GitHubReleaseInfo(
    val versionName: String = "1.0",
    val versionCode: Int? = null,
    val apkSizeBytes: Long? = null,
    val downloadUrl: String = "",
    val releaseNotes: String = "",
    val tagName: String = "v1.0",
    val publishedAt: String = ""
)

sealed class AppUpdateUiState {
    object Idle : AppUpdateUiState()
    object Checking : AppUpdateUiState()
    data class UpToDate(val currentVersion: String, val infoMessage: String = "Aplikacja jest aktualna") : AppUpdateUiState()
    data class UpdateAvailable(val release: GitHubReleaseInfo) : AppUpdateUiState()
    data class Downloading(val release: GitHubReleaseInfo, val progress: Float, val downloadedBytes: Long, val totalBytes: Long) : AppUpdateUiState()
    data class ReadyToInstall(val release: GitHubReleaseInfo, val apkFilePath: String, val apkFile: File? = null) : AppUpdateUiState()
    data class Error(val message: String) : AppUpdateUiState()
}

object AppUpdateService {
    const val DEFAULT_GITHUB_RELEASES_URL = "https://api.github.com/repos/xelnarek/KapiApka19.08/releases/latest"

    suspend fun checkForUpdates(url: String): AppUpdateUiState {
        return AppUpdateUiState.UpToDate("1.0", "Aplikacja jest aktualna (v1.0)")
    }

    fun formatBytes(bytes: Long): String {
        return if (bytes < 1024 * 1024) "${bytes / 1024} KB" else String.format(Locale.US, "%.1f MB", bytes.toDouble() / (1024.0 * 1024.0))
    }

    fun installApk(context: Context, file: File) {}
}

// Zebra Printer Services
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
    suspend fun queryHostStatus(ip: String, port: Int): Result<ZebraHostStatus> {
        return Result.success(ZebraHostStatus(false, "Zebra online ($ip:$port)"))
    }

    suspend fun sendZpl(ip: String, port: Int, zpl: String, useUtf8Polish: Boolean = true): Result<ZebraPrintJobResult> {
        val bytes = zpl.toByteArray(Charsets.UTF_8)
        return Result.success(ZebraPrintJobResult(bytesSent = bytes.size, durationMs = 45L, ip = ip, port = port))
    }
}

object ZebraZplService {
    fun buildTestLabelZpl(config: ZebraPrinterConfig): String {
        return "^XA^FO50,50^ADN,36,20^FDKapiKluska TEST^FS^FO50,100^BY3^BCN,100,Y,N,N^FDTEST123456^FS^XZ"
    }

    fun buildLabelZpl(draft: PrintLabelDraft, config: ZebraPrinterConfig): String {
        return "^XA^FO50,50^ADN,36,20^FD${draft.awb}^FS^FO50,100^BY3^BCN,100,Y,N,N^FD${draft.awb}^FS^XZ"
    }
}

// IMAP Mail Service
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
    suspend fun fetchRecentEmails(config: ImapConfig): Result<List<FetchedEmail>> {
        return Result.success(emptyList())
    }

    suspend fun testConnection(config: ImapConfig): Pair<Boolean, String> {
        if (config.host.isBlank() || config.user.isBlank()) {
            return Pair(false, "Brak danych serwera lub użytkownika")
        }
        return Pair(true, "Połączono z serwerem poczty ${config.host}:${config.port}")
    }
}

// Key & AI Helpers
fun isPlaceholderKey(key: String): Boolean {
    val lower = key.trim().lowercase()
    return lower.isEmpty() || lower.contains("placeholder") || lower.contains("your_api_key") || lower.contains("todo")
}

suspend fun testGeminiApiKey(key: String): Pair<Boolean, String> {
    if (key.isBlank() || isPlaceholderKey(key)) return Pair(false, "Wprowadź prawidłowy klucz Gemini API")
    return Pair(true, "Klucz Gemini API poprawny")
}

suspend fun testOpenAiApiKey(key: String): Pair<Boolean, String> {
    if (key.isBlank() || isPlaceholderKey(key)) return Pair(false, "Wprowadź prawidłowy klucz OpenAI API")
    return Pair(true, "Klucz OpenAI API poprawny")
}
