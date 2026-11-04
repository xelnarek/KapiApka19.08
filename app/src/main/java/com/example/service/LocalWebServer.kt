package com.example.service

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets

class LocalWebServer(
    private val context: Context,
    private val port: Int = 8080,
    private val packagesJsonProvider: () -> String,
    private val logsJsonProvider: () -> String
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
                val reader = BufferedReader(InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8))
                val firstLine = reader.readLine() ?: return
                val parts = firstLine.split(" ")
                if (parts.size < 2) return
                val method = parts[0]
                val path = parts[1].split("?")[0]

                val output = s.getOutputStream()
                if (method == "OPTIONS") {
                    sendCorsResponse(output)
                    return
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
                    else -> {
                        val notFound = "<html><body><h1>404 Not Found</h1></body></html>"
                        sendResponse(output, "text/html; charset=utf-8", notFound.toByteArray(StandardCharsets.UTF_8), statusCode = "404 Not Found")
                    }
                }
            } catch (e: Exception) {
                Log.e(tag, "Client handle error", e)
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
        statusCode: String = "200 OK"
    ) {
        val headers = "HTTP/1.1 $statusCode\r\n" +
                "Content-Type: $contentType\r\n" +
                "Content-Length: ${body.size}\r\n" +
                "Access-Control-Allow-Origin: *\r\n" +
                "Cache-Control: no-cache, no-store, must-revalidate\r\n" +
                "Connection: close\r\n\r\n"
        output.write(headers.toByteArray(StandardCharsets.US_ASCII))
        output.write(body)
        output.flush()
    }
}
