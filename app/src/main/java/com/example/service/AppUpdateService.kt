package com.example.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class AppReleaseInfo(
    val versionName: String,
    val versionCode: Int?,
    val releaseTitle: String,
    val changelog: String,
    val apkDownloadUrl: String?,
    val releasePageUrl: String,
    val apkSizeBytes: Long?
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
    private const val FALLBACK_GITHUB_RELEASES_LIST_URL =
        "https://api.github.com/repos/xelnarek/KapiApka19.08/releases?per_page=1"
    const val DEFAULT_RELEASES_PAGE_URL =
        "https://github.com/xelnarek/KapiApka19.08/releases"

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun isNewerVersion(
        remoteVersionName: String,
        remoteVersionCode: Int? = null,
        currentVersionName: String = BuildConfig.VERSION_NAME,
        currentVersionCode: Int = BuildConfig.VERSION_CODE
    ): Boolean {
        if (remoteVersionCode != null && remoteVersionCode > currentVersionCode) {
            return true
        }
        val remoteParts = parseVersionParts(remoteVersionName)
        val currentParts = parseVersionParts(currentVersionName)
        if (remoteParts.isEmpty()) return false
        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
    }

    internal fun parseVersionParts(raw: String): List<Int> {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
        return Regex("\\d+").findAll(cleaned).mapNotNull { it.value.toIntOrNull() }.toList()
    }

    internal fun parseGitHubReleaseJson(jsonBody: String): AppReleaseInfo? {
        val obj = runCatching { JSONObject(jsonBody) }.getOrNull() ?: return null
        val tagName = obj.optString("tag_name").trim().ifBlank { obj.optString("name").trim() }
        if (tagName.isBlank()) return null

        val releaseTitle = obj.optString("name").trim().ifBlank { tagName }
        val body = obj.optString("body").trim()
        val htmlUrl = obj.optString("html_url").trim().ifBlank { DEFAULT_RELEASES_PAGE_URL }

        var apkUrl: String? = null
        var apkSize: Long? = null
        val assets = obj.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val assetName = asset.optString("name")
                val downloadUrl = asset.optString("browser_download_url")
                if (assetName.endsWith(".apk", ignoreCase = true) && downloadUrl.isNotBlank()) {
                    apkUrl = downloadUrl
                    apkSize = asset.optLong("size", -1L).takeIf { it > 0L }
                    break
                }
            }
        }

        val embeddedBuildCode = Regex("(?:build|versionCode|vc)[:=\\s]+(\\d+)", RegexOption.IGNORE_CASE)
            .find("$releaseTitle\n$body")
            ?.groupValues
            ?.getOrNull(1)
            ?.toIntOrNull()

        return AppReleaseInfo(
            versionName = tagName.removePrefix("v").removePrefix("V"),
            versionCode = embeddedBuildCode,
            releaseTitle = releaseTitle,
            changelog = body.ifBlank { "Nowe wydanie aplikacji KapiKluska." },
            apkDownloadUrl = apkUrl,
            releasePageUrl = htmlUrl,
            apkSizeBytes = apkSize
        )
    }

    internal fun parseCustomManifestJson(jsonBody: String, fallbackPageUrl: String): AppReleaseInfo? {
        val obj = runCatching { JSONObject(jsonBody) }.getOrNull() ?: return null
        val versionName = obj.optString("versionName").trim()
            .ifBlank { obj.optString("version").trim() }
        val apkUrl = obj.optString("apkUrl").trim()
            .ifBlank { obj.optString("downloadUrl").trim() }
            .ifBlank { obj.optString("url").trim() }
        if (versionName.isBlank() && !obj.has("versionCode")) return null
        val versionCode = if (obj.has("versionCode")) obj.optInt("versionCode", -1).takeIf { it > 0 } else null
        val changelog = obj.optString("changelog").trim()
            .ifBlank { obj.optString("notes").trim() }
            .ifBlank { "Aktualizacja z własnego źródła APK." }
        val pageUrl = obj.optString("releasePageUrl").trim().ifBlank { fallbackPageUrl }

        return AppReleaseInfo(
            versionName = versionName.ifBlank { "build-${versionCode ?: BuildConfig.VERSION_CODE}" },
            versionCode = versionCode,
            releaseTitle = obj.optString("title").trim().ifBlank { "KapiKluska v${versionName.ifBlank { versionCode?.toString() ?: "" }}" },
            changelog = changelog,
            apkDownloadUrl = apkUrl.ifBlank { null },
            releasePageUrl = pageUrl,
            apkSizeBytes = obj.optLong("sizeBytes", -1L).takeIf { it > 0L }
        )
    }

    suspend fun checkForUpdates(sourceUrl: String = DEFAULT_GITHUB_RELEASES_URL): AppUpdateUiState =
        withContext(Dispatchers.IO) {
            val cleanUrl = sourceUrl.trim().ifBlank { DEFAULT_GITHUB_RELEASES_URL }
            if (!cleanUrl.startsWith("http://", ignoreCase = true) &&
                !cleanUrl.startsWith("https://", ignoreCase = true)
            ) {
                return@withContext AppUpdateUiState.Error("Nieprawidłowy adres źródła aktualizacji (wymagany http:// lub https://).")
            }

            if (cleanUrl.endsWith(".apk", ignoreCase = true)) {
                return@withContext AppUpdateUiState.UpdateAvailable(
                    AppReleaseInfo(
                        versionName = "APK zewnętrzny",
                        versionCode = null,
                        releaseTitle = "Paczka instalacyjna APK",
                        changelog = "Bezpośredni plik APK z adresu:\n$cleanUrl\n\nAktualizacja zachowa dane aplikacji, jeśli paczka ma ten sam podpis.",
                        apkDownloadUrl = cleanUrl,
                        releasePageUrl = cleanUrl,
                        apkSizeBytes = null
                    )
                )
            }

            try {
                val releaseInfo = fetchReleaseInfo(cleanUrl)
                    ?: return@withContext AppUpdateUiState.UpToDate(
                        currentVersion = BuildConfig.VERSION_NAME,
                        latestVersion = BuildConfig.VERSION_NAME,
                        infoMessage = "Masz najnowszą dostępną wersję v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE}). Brak nowszego wydania APK w repozytorium."
                    )

                val newer = isNewerVersion(
                    remoteVersionName = releaseInfo.versionName,
                    remoteVersionCode = releaseInfo.versionCode
                )
                if (newer) {
                    AppUpdateUiState.UpdateAvailable(releaseInfo)
                } else {
                    AppUpdateUiState.UpToDate(
                        currentVersion = BuildConfig.VERSION_NAME,
                        latestVersion = releaseInfo.versionName,
                        infoMessage = "Aplikacja jest aktualna: v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE}). Najnowsze wydanie: v${releaseInfo.versionName}."
                    )
                }
            } catch (e: Exception) {
                AppUpdateUiState.Error("Błąd sprawdzania aktualizacji: ${e.localizedMessage ?: "brak odpowiedzi serwera"}")
            }
        }

    private fun fetchReleaseInfo(url: String): AppReleaseInfo? {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json, application/json")
            .header("User-Agent", "KapiKluska-Android/${BuildConfig.VERSION_NAME}")
            .build()

        client.newCall(req).execute().use { resp ->
            if (resp.code == 404 && url == DEFAULT_GITHUB_RELEASES_URL) {
                val fallbackReq = Request.Builder()
                    .url(FALLBACK_GITHUB_RELEASES_LIST_URL)
                    .header("Accept", "application/vnd.github+json, application/json")
                    .header("User-Agent", "KapiKluska-Android/${BuildConfig.VERSION_NAME}")
                    .build()
                client.newCall(fallbackReq).execute().use { listResp ->
                    if (!listResp.isSuccessful) {
                        if (listResp.code == 404) return null
                        throw IllegalStateException("HTTP ${listResp.code}")
                    }
                    val arrBody = listResp.body?.string().orEmpty().trim()
                    val arr = runCatching { org.json.JSONArray(arrBody) }.getOrNull() ?: return null
                    if (arr.length() == 0) return null
                    val first = arr.optJSONObject(0) ?: return null
                    return parseGitHubReleaseJson(first.toString())
                }
            }

            if (resp.code == 404) return null
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code}")
            }
            val body = resp.body?.string().orEmpty()
            return parseCustomManifestJson(body, url) ?: parseGitHubReleaseJson(body)
        }
    }

    suspend fun downloadApk(
        context: Context,
        release: AppReleaseInfo,
        onProgress: (percent: Int, downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<Pair<File, String>> = withContext(Dispatchers.IO) {
        val url = release.apkDownloadUrl?.trim()
            ?.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
            ?: return@withContext Result.failure(IllegalStateException("To wydanie nie zawiera bezpośredniego pliku .apk do pobrania."))

        try {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            updatesDir.listFiles()?.forEach { oldFile ->
                if (oldFile.name.endsWith(".tmp", true) || oldFile.name.endsWith(".apk", true)) {
                    oldFile.delete()
                }
            }

            val safeVer = release.versionName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "latest" }
            val tempFile = File(updatesDir, "KapiKluska-v$safeVer.apk.tmp")
            val finalFile = File(updatesDir, "KapiKluska-v$safeVer.apk")

            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "KapiKluska-Android/${BuildConfig.VERSION_NAME}")
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Pobieranie nieudane: HTTP ${resp.code}"))
                }
                val body = resp.body ?: return@withContext Result.failure(IllegalStateException("Pusta odpowiedź serwera."))
                val totalBytes = body.contentLength().takeIf { it > 0L } ?: (release.apkSizeBytes ?: -1L)

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var downloaded = 0L
                        var lastReportedPct = -1
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val pct = if (totalBytes > 0L) {
                                ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            } else {
                                -1
                            }
                            if (pct != lastReportedPct || downloaded == totalBytes) {
                                lastReportedPct = pct
                                onProgress(pct.coerceAtLeast(0), downloaded, totalBytes)
                            }
                        }
                        output.flush()
                    }
                }
            }

            if (!hasValidApkZipHeader(tempFile)) {
                tempFile.delete()
                return@withContext Result.failure(IllegalStateException("Pobrany plik nie jest prawidłowym archiwum APK."))
            }

            if (finalFile.exists()) finalFile.delete()
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }

            val sha256 = computeSha256(finalFile).take(16)
            Result.success(finalFile to sha256)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    internal fun hasValidApkZipHeader(file: File): Boolean {
        if (!file.exists() || file.length() < 1024L) return false
        return runCatching {
            FileInputStream(file).use { fis ->
                val header = ByteArray(4)
                fis.read(header) == 4 &&
                    header[0] == 0x50.toByte() && // P
                    header[1] == 0x4B.toByte() && // K
                    header[2] == 0x03.toByte() &&
                    header[3] == 0x04.toByte()
            }
        }.getOrDefault(false)
    }

    private fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { fis ->
            val buf = ByteArray(16 * 1024)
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
            runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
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
        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
