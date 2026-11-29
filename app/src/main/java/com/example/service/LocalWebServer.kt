package com.example.service

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets

class LocalWebServer(
    private val context: Context,
    private val port: Int = 8080,
    private val packagesJsonProvider: () -> String,
    private val logsJsonProvider: () -> String,
    private val onUpdateStatus: ((id: String, status: String, dest: String) -> Unit)? = null,
    private val onDeletePackage: ((id: String) -> Unit)? = null,
    private val onAddPackage: ((awb: String, colli: Int, weight: Double, dest: String, status: String) -> Unit)? = null
) {
    private val tag = "LocalWebServer"
    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.IO)
    var isRunning = false
        private set

    fun start() {
        if (isRunning) return
        serverJob = scope.launch {
            try {
                serverSocket = ServerSocket(port)
                isRunning = true
                Log.i(tag, "Local Web Server started on port $port")
                while (isActive && isRunning) {
                    try {
                        val clientSocket = serverSocket?.accept() ?: break
                        launch {
                            handleClient(clientSocket)
                        }
                    } catch (e: Exception) {
                        if (!isRunning) break
                        Log.e(tag, "Accept error", e)
                    }
                }
            } catch (e: Exception) {
                Log.e(tag, "Server socket error on port $port", e)
            } finally {
                isRunning = false
            }
        }
    }

    fun stop() {
        isRunning = false
        try {
            serverSocket?.close()
        } catch (_: Exception) {}
        serverJob?.cancel()
        serverJob = null
        serverSocket = null
    }

    private fun handleClient(socket: Socket) {
        socket.use { s ->
            try {
                s.soTimeout = 8000
                val input = java.io.BufferedInputStream(s.getInputStream())
                val firstLine = readAsciiLine(input) ?: return
                val parts = firstLine.split(" ")
                if (parts.size < 2) return
                val method = parts[0]
                val path = parts[1].split("?")[0]

                var contentLength = 0
                var line = readAsciiLine(input)
                while (!line.isNullOrEmpty()) {
                    if (line.startsWith("Content-Length:", ignoreCase = true)) {
                        contentLength = line.substringAfter(":").trim().toIntOrNull() ?: 0
                    }
                    line = readAsciiLine(input)
                }

                val body = if (contentLength > 0) {
                    val safeLen = minOf(contentLength, 2 * 1024 * 1024)
                    val buffer = ByteArray(safeLen)
                    var readTotal = 0
                    while (readTotal < safeLen) {
                        val r = input.read(buffer, readTotal, safeLen - readTotal)
                        if (r <= 0) break
                        readTotal += r
                    }
                    String(buffer, 0, readTotal, StandardCharsets.UTF_8)
                } else ""

                val output = s.getOutputStream()
                if (method == "OPTIONS") {
                    sendCorsResponse(output)
                    return
                }

                if (method == "POST") {
                    when (path) {
                        "/api/update_status" -> {
                            val json = runCatching { org.json.JSONObject(body) }.getOrNull()
                            val id = json?.optString("id") ?: ""
                            val status = json?.optString("status") ?: ""
                            val dest = json?.optString("dest") ?: ""
                            if (id.isNotBlank()) onUpdateStatus?.invoke(id, status, dest)
                            sendResponse(output, "application/json; charset=utf-8", """{"status":"ok"}""".toByteArray(StandardCharsets.UTF_8))
                            return
                        }
                        "/api/bulk_update" -> {
                            val json = runCatching { org.json.JSONObject(body) }.getOrNull()
                            val ids = json?.optJSONArray("ids")
                            val status = json?.optString("status") ?: ""
                            val dest = json?.optString("dest") ?: ""
                            if (ids != null) {
                                for (i in 0 until ids.length()) {
                                    val id = ids.optString(i)
                                    if (id.isNotBlank()) onUpdateStatus?.invoke(id, status, dest)
                                }
                            }
                            sendResponse(output, "application/json; charset=utf-8", """{"status":"ok"}""".toByteArray(StandardCharsets.UTF_8))
                            return
                        }
                        "/api/delete" -> {
                            val json = runCatching { org.json.JSONObject(body) }.getOrNull()
                            val id = json?.optString("id") ?: ""
                            if (id.isNotBlank()) onDeletePackage?.invoke(id)
                            sendResponse(output, "application/json; charset=utf-8", """{"status":"ok"}""".toByteArray(StandardCharsets.UTF_8))
                            return
                        }
                        "/api/bulk_delete" -> {
                            val json = runCatching { org.json.JSONObject(body) }.getOrNull()
                            val ids = json?.optJSONArray("ids")
                            if (ids != null) {
                                for (i in 0 until ids.length()) {
                                    val id = ids.optString(i)
                                    if (id.isNotBlank()) onDeletePackage?.invoke(id)
                                }
                            }
                            sendResponse(output, "application/json; charset=utf-8", """{"status":"ok"}""".toByteArray(StandardCharsets.UTF_8))
                            return
                        }
                        "/api/add" -> {
                            val json = runCatching { org.json.JSONObject(body) }.getOrNull()
                            val awb = json?.optString("awb") ?: ""
                            val colli = json?.optInt("colli", 1) ?: 1
                            val weight = json?.optDouble("weight", 0.0) ?: 0.0
                            val dest = json?.optString("dest") ?: "PATON"
                            val status = json?.optString("status") ?: "DOSTARCZONA"
                            if (awb.isNotBlank()) onAddPackage?.invoke(awb, colli, weight, dest, status)
                            sendResponse(output, "application/json; charset=utf-8", """{"status":"ok"}""".toByteArray(StandardCharsets.UTF_8))
                            return
                        }
                        "/api/bulk_add" -> {
                            val json = runCatching { org.json.JSONObject(body) }.getOrNull()
                            val items = json?.optJSONArray("items")
                            if (items != null) {
                                for (i in 0 until items.length()) {
                                    val obj = items.optJSONObject(i) ?: continue
                                    val awb = obj.optString("awb")
                                    val colli = obj.optInt("colli", 1)
                                    val weight = obj.optDouble("weight", 0.0)
                                    val dest = obj.optString("dest", "PATON")
                                    val status = obj.optString("status", "OCZEKIWANIE")
                                    if (awb.isNotBlank()) onAddPackage?.invoke(awb, colli, weight, dest, status)
                                }
                            }
                            sendResponse(output, "application/json; charset=utf-8", """{"status":"ok"}""".toByteArray(StandardCharsets.UTF_8))
                            return
                        }
                    }
                }

                when (path) {
                    "/", "/index.html", "/admin_panel.html" -> {
                        val html = getHtmlContent()
                        sendResponse(output, "text/html; charset=utf-8", html.toByteArray(StandardCharsets.UTF_8))
                    }
                    "/api/packages" -> {
                        val json = packagesJsonProvider()
                        sendResponse(output, "application/json; charset=utf-8", json.toByteArray(StandardCharsets.UTF_8))
                    }
                    "/api/logs" -> {
                        val json = logsJsonProvider()
                        sendResponse(output, "application/json; charset=utf-8", json.toByteArray(StandardCharsets.UTF_8))
                    }
                    "/api/status" -> {
                        val status = """{"status":"ok","app":"KapiKluska WMS Control Tower","port":$port}"""
                        sendResponse(output, "application/json; charset=utf-8", status.toByteArray(StandardCharsets.UTF_8))
                    }
                    "/audyt.pdf", "/api/audyt.pdf", "/audit.pdf" -> {
                        val pdfBytes = getAuditPdfBytes()
                        sendResponse(
                            output,
                            "application/pdf",
                            pdfBytes,
                            extraHeaders = "Content-Disposition: inline; filename=\"Audyt_Techniczny_KapiKluska_WMS.pdf\"\r\n"
                        )
                    }
                    else -> {
                        if (path.startsWith("/vendor/")) {
                            val assetBytes = getVendorAssetBytes(path)
                            if (assetBytes != null) {
                                sendResponse(output, getMimeType(path), assetBytes)
                                return
                            }
                        }
                        val notFound = "<html><body><h1>404 Not Found</h1></body></html>"
                        sendResponse(output, "text/html; charset=utf-8", notFound.toByteArray(StandardCharsets.UTF_8), statusCode = "404 Not Found")
                    }
                }
            } catch (e: Exception) {
                Log.e(tag, "Client handle error", e)
            }
        }
    }

    private fun getAuditPdfBytes(): ByteArray {
        return try {
            val file = java.io.File(context.cacheDir, "Audyt_Techniczny_KapiKluska_WMS.pdf")
            if (file.exists() && file.length() > 500) {
                file.readBytes()
            } else {
                context.assets.open("Audyt_Techniczny_KapiKluska_WMS.pdf").use { it.readBytes() }
            }
        } catch (_: Exception) {
            try {
                context.assets.open("Audyt_Techniczny_KapiKluska_WMS.pdf").use { it.readBytes() }
            } catch (_: Exception) {
                com.example.util.AuditReportPdfGenerator.generateFallbackReportText().toByteArray(StandardCharsets.UTF_8)
            }
        }
    }

    private fun getHtmlContent(): String {
        return try {
            context.assets.open("admin_panel.html").bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
        } catch (e: Exception) {
            "<html><body><h1>KapiKluska Control Tower</h1><p>Błąd odczytu zasobu admin_panel.html: ${e.message}</p></body></html>"
        }
    }

    private fun getVendorAssetBytes(requestPath: String): ByteArray? {
        val cleanPath = requestPath.removePrefix("/").trim()
        if (!cleanPath.startsWith("vendor/") || cleanPath.contains("..") || cleanPath.contains("\\")) {
            return null
        }
        return try {
            context.assets.open(cleanPath).use { it.readBytes() }
        } catch (_: Exception) {
            null
        }
    }

    private fun getMimeType(path: String): String = when {
        path.endsWith(".js", ignoreCase = true) -> "application/javascript; charset=utf-8"
        path.endsWith(".css", ignoreCase = true) -> "text/css; charset=utf-8"
        path.endsWith(".ttf", ignoreCase = true) -> "font/ttf"
        path.endsWith(".woff2", ignoreCase = true) -> "font/woff2"
        path.endsWith(".svg", ignoreCase = true) -> "image/svg+xml"
        path.endsWith(".json", ignoreCase = true) -> "application/json; charset=utf-8"
        else -> "application/octet-stream"
    }

    private fun sendCorsResponse(output: OutputStream) {
        val headers = "HTTP/1.1 204 No Content\r\n" +
                "Access-Control-Allow-Origin: *\r\n" +
                "Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n" +
                "Access-Control-Allow-Headers: Content-Type, Authorization\r\n" +
                "Connection: close\r\n\r\n"
        output.write(headers.toByteArray(StandardCharsets.US_ASCII))
        output.flush()
    }

    private fun sendResponse(
        output: OutputStream,
        contentType: String,
        body: ByteArray,
        statusCode: String = "200 OK",
        extraHeaders: String = ""
    ) {
        val headers = "HTTP/1.1 $statusCode\r\n" +
                "Content-Type: $contentType\r\n" +
                "Content-Length: ${body.size}\r\n" +
                "Access-Control-Allow-Origin: *\r\n" +
                extraHeaders +
                "Cache-Control: no-cache, no-store, must-revalidate\r\n" +
                "Connection: close\r\n\r\n"
        output.write(headers.toByteArray(StandardCharsets.US_ASCII))
        output.write(body)
        output.flush()
    }

    private fun readAsciiLine(input: BufferedInputStream): String? {
        val baos = ByteArrayOutputStream(128)
        var b = input.read()
        if (b == -1) return null
        while (b != -1) {
            if (b == '\n'.code) break
            if (b != '\r'.code) baos.write(b)
            b = input.read()
        }
        return baos.toString(StandardCharsets.UTF_8.name())
    }
}
