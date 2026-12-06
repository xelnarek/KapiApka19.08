package com.example.service

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class AppReleaseInfo(
    val versionName: String,
    val versionCode: Int? = null,
    val releaseTitle: String,
    val changelog: String,
    val apkDownloadUrl: String? = null,
    val releasePageUrl: String,
    val apkSizeBytes: Long? = null
)

sealed interface AppUpdateUiState {
    data object Idle : AppUpdateUiState
    data object Checking : AppUpdateUiState
    data class UpToDate(
        val currentVersion: String,
        val latestVersion: String,
        val infoMessage: String
    ) : AppUpdateUiState

    data class UpdateAvailable(val release: AppReleaseInfo) : AppUpdateUiState
    data class Downloading(
        val release: AppReleaseInfo,
        val progressPercent: Int,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : AppUpdateUiState

    data class ReadyToInstall(
        val release: AppReleaseInfo,
        val apkFilePath: String,
        val sha256Short: String
    ) : AppUpdateUiState

    data class Error(val message: String) : AppUpdateUiState
}

object AppUpdateService {
    const val DEFAULT_GITHUB_RELEASES_URL =
        "https://api.github.com/repos/xelnarek/KapiApka19.08/releases/latest"
    const val DEFAULT_RELEASES_PAGE_URL =
        "https://github.com/xelnarek/KapiApka19.08/releases"
    private const val FALLBACK_GITHUB_RELEASES_LIST_URL =
        "https://api.github.com/repos/xelnarek/KapiApka19.08/releases?per_page=1"

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun checkForUpdates(
        sourceUrl: String = DEFAULT_GITHUB_RELEASES_URL
    ): AppUpdateUiState = withContext(Dispatchers.IO) {
        val currentVersionName = BuildConfig.VERSION_NAME
        val currentVersionCode = BuildConfig.VERSION_CODE
        val cleanUrl = sourceUrl.trim().ifBlank { DEFAULT_GITHUB_RELEASES_URL }

        try {
            val release = runCatching { fetchReleaseInfo(cleanUrl) }.getOrElse { primaryErr ->
                if (cleanUrl == DEFAULT_GITHUB_RELEASES_URL) {
                    fetchReleaseInfo(FALLBACK_GITHUB_RELEASES_LIST_URL)
                } else {
                    throw primaryErr
                }
            }

            if (isNewerVersion(
                    remoteVersionName = release.versionName,
                    remoteVersionCode = release.versionCode,
                    currentVersionName = currentVersionName,
                    currentVersionCode = currentVersionCode
                )
            ) {
                AppUpdateUiState.UpdateAvailable(release)
            } else {
                AppUpdateUiState.UpToDate(
                    currentVersion = currentVersionName,
                    latestVersion = release.versionName,
                    infoMessage = "Posiadasz najnowszą wersję KapiKluska v$currentVersionName (build $currentVersionCode)."
                )
            }
        } catch (e: Exception) {
            AppUpdateUiState.Error(
                e.localizedMessage ?: e.message ?: "Nie udało się sprawdzić aktualizacji."
            )
        }
    }

    private fun fetchReleaseInfo(url: String): AppReleaseInfo {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json, application/json")
            .header("User-Agent", "KapiKluska-Android/1.4")
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            val code = response.code
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("Błąd serwera aktualizacji: HTTP $code")
            }
            if (body.isBlank()) {
                throw IllegalStateException("Pusta odpowiedź serwera aktualizacji.")
            }

            val trimmed = body.trim()
            return if (trimmed.startsWith("[")) {
                val arr = JSONArray(trimmed)
                if (arr.length() == 0) {
                    throw IllegalStateException("Brak opublikowanych wydań w repozytorium.")
                }
                parseGitHubReleaseJson(arr.getJSONObject(0).toString())
            } else {
                val obj = JSONObject(trimmed)
                if (obj.has("tag_name") || obj.has("assets")) {
                    parseGitHubReleaseJson(trimmed)
                } else {
                    parseCustomManifestJson(trimmed, url)
                }
            }
        }
    }

    internal fun parseGitHubReleaseJson(jsonBody: String): AppReleaseInfo {
        val obj = JSONObject(jsonBody)
        val rawTag = obj.optString("tag_name", "").trim()
        val rawName = obj.optString("name", "").trim()
        val versionName = rawTag
            .removePrefix("v")
            .removePrefix("V")
            .ifBlank {
                rawName.removePrefix("v").removePrefix("V").ifBlank { "1.0" }
            }
        val body = obj.optString("body", "").trim()
            .ifBlank { "Nowe wydanie aplikacji KapiKluska." }
        val htmlUrl = obj.optString("html_url", "").trim()
            .ifBlank { DEFAULT_RELEASES_PAGE_URL }

        var apkUrl: String? = null
        var apkSize: Long? = null
        val assets = obj.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name", "").trim()
                val dl = asset.optString("browser_download_url", "").trim()
                if (name.endsWith(".apk", ignoreCase = true) || dl.endsWith(".apk", ignoreCase = true)) {
                    apkUrl = dl.ifBlank { null }
                    val sz = asset.optLong("size", -1L)
                    apkSize = sz.takeIf { it > 0L }
                    break
                }
            }
        }

        val buildRegex = Regex("(?:build|versionCode|vc)[:=\\s]+(\\d+)", RegexOption.IGNORE_CASE)
        val parsedCode = buildRegex.find("$rawName\n$body")?.groupValues?.getOrNull(1)?.toIntOrNull()

        val title = rawName.ifBlank { "KapiKluska v$versionName" }
        return AppReleaseInfo(
            versionName = versionName,
            versionCode = parsedCode,
            releaseTitle = title,
            changelog = body,
            apkDownloadUrl = apkUrl,
            releasePageUrl = htmlUrl,
            apkSizeBytes = apkSize
        )
    }

    internal fun parseCustomManifestJson(
        jsonBody: String,
        fallbackPageUrl: String
    ): AppReleaseInfo {
        val obj = JSONObject(jsonBody)
        val rawVersion = obj.optString("versionName", "").trim()
            .ifBlank { obj.optString("version", "").trim() }
            .removePrefix("v")
            .removePrefix("V")
            .ifBlank { "1.0" }

        val apkUrl = obj.optString("apkUrl", "").trim()
            .ifBlank { obj.optString("downloadUrl", "").trim() }
            .ifBlank { obj.optString("url", "").trim() }
            .ifBlank { null }

        val versionCode = obj.optInt("versionCode", -1).takeIf { it > 0 }
        val changelog = obj.optString("changelog", "").trim()
            .ifBlank { obj.optString("notes", "").trim() }
            .ifBlank { "Aktualizacja z własnego źródła APK." }
        val pageUrl = obj.optString("releasePageUrl", "").trim()
            .ifBlank { fallbackPageUrl.ifBlank { DEFAULT_RELEASES_PAGE_URL } }

        val rawTitle = obj.optString("title", "").trim()
        val title = rawTitle.ifBlank {
            if (versionCode != null) "KapiKluska v$rawVersion (build-$versionCode)"
            else "KapiKluska v$rawVersion"
        }
        val sizeBytes = obj.optLong("sizeBytes", -1L).takeIf { it > 0L }

        return AppReleaseInfo(
            versionName = rawVersion,
            versionCode = versionCode,
            releaseTitle = title,
            changelog = changelog,
            apkDownloadUrl = apkUrl,
            releasePageUrl = pageUrl,
            apkSizeBytes = sizeBytes
        )
    }

    internal fun parseVersionParts(raw: String): List<Int> {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
        return Regex("\\d+").findAll(cleaned).mapNotNull { it.value.toIntOrNull() }.toList()
    }

    fun isNewerVersion(
        remoteVersionName: String,
        remoteVersionCode: Int?,
        currentVersionName: String,
        currentVersionCode: Int
    ): Boolean {
        val remoteParts = parseVersionParts(remoteVersionName)
        val currentParts = parseVersionParts(currentVersionName)
        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        if (remoteVersionCode != null && remoteVersionCode > currentVersionCode) {
            return true
        }
        return false
    }

    internal fun hasValidApkZipHeader(file: File): Boolean {
        if (!file.exists() || file.length() < 4L) return false
        return runCatching {
            FileInputStream(file).use { fis ->
                val header = ByteArray(4)
                val read = fis.read(header)
                read == 4 &&
                    header[0] == 'P'.code.toByte() &&
                    header[1] == 'K'.code.toByte() &&
                    header[2].toInt() == 3 &&
                    header[3].toInt() == 4
            }
        }.getOrDefault(false)
    }

    suspend fun downloadApk(
        context: Context,
        release: AppReleaseInfo,
        onProgress: (progressPercent: Int, downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<Pair<File, String>> = withContext(Dispatchers.IO) {
        val url = release.apkDownloadUrl?.trim().orEmpty()
        if (url.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("To wydanie nie zawiera bezpośredniego pliku .apk do pobrania.")
            )
        }

        try {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            updatesDir.listFiles()?.forEach { oldFile ->
                if (oldFile.name.endsWith(".apk") || oldFile.name.endsWith(".apk.tmp")) {
                    oldFile.delete()
                }
            }

            val safeVersion = release.versionName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val tempFile = File(updatesDir, "kapikluska-$safeVersion.apk.tmp")
            val finalFile = File(updatesDir, "kapikluska-$safeVersion.apk")

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "KapiKluska-Android/1.4")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Pobieranie nieudane: HTTP ${response.code}")
                    )
                }
                val body = response.body ?: return@withContext Result.failure(
                    IllegalStateException("Pusta odpowiedź serwera.")
                )
                val totalBytes = body.contentLength().takeIf { it > 0L } ?: (release.apkSizeBytes ?: -1L)
                var downloaded = 0L
                var lastPct = -1

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16384)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val pct = if (totalBytes > 0L) {
                                ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            } else 0
                            if (pct != lastPct) {
                                lastPct = pct
                                onProgress(pct, downloaded, totalBytes)
                            }
                        }
                        output.flush()
                    }
                }
            }

            if (!hasValidApkZipHeader(tempFile)) {
                tempFile.delete()
                return@withContext Result.failure(
                    IllegalStateException("Pobrany plik nie jest prawidłowym archiwum APK.")
                )
            }

            if (finalFile.exists()) finalFile.delete()
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }

            val shaShort = computeSha256(finalFile).take(12)
            Result.success(finalFile to shaShort)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { fis ->
            val buf = ByteArray(16384)
            while (true) {
                val read = fis.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                context.packageManager.canRequestPackageInstalls()
            }.getOrDefault(false)
        } else {
            true
        }
    }

    fun buildUnknownSourcesSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun buildInstallApkIntent(context: Context, apkFile: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
