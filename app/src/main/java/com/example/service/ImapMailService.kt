package com.example.service

import android.util.Base64
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.util.Locale
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

data class ImapConfig(
    val host: String = "imap.gmail.com",
    val port: Int = 993,
    val user: String = "",
    val pass: String = "",
    val subjectFilter: String = "",
    val maxEmailsToFetch: Int = 15,
    val markAsRead: Boolean = false
)

data class FetchedEmail(
    val id: String,
    val subject: String,
    val from: String,
    val date: String,
    val content: String
)

object ImapMailService {
    private const val TAG = "ImapMailService"

    suspend fun testConnection(config: ImapConfig): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        if (config.user.isBlank() || config.pass.isBlank()) {
            return@withContext Pair(false, "Wpisz login/e-mail i hasło do skrzynki.")
        }
        var socket: SSLSocket? = null
        try {
            val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
            socket = factory.createSocket(config.host, config.port) as SSLSocket
            socket.soTimeout = 15000

            val reader = BufferedReader(InputStreamReader(socket.inputStream, StandardCharsets.UTF_8))
            val writer = BufferedWriter(OutputStreamWriter(socket.outputStream, StandardCharsets.UTF_8))

            // Read greeting
            val greeting = reader.readLine() ?: ""
            if (!greeting.startsWith("* OK")) {
                return@withContext Pair(false, "Serwer IMAP nie odpowiedział poprawnie: $greeting")
            }

            // Send LOGIN
            writer.write("A1 LOGIN \"${config.user.replace("\"", "\\\"")}\" \"${config.pass.replace("\"", "\\\"")}\"\r\n")
            writer.flush()

            var loginOk = false
            var errorDetail = ""
            while (true) {
                val line = reader.readLine() ?: break
                if (line.startsWith("A1 OK")) {
                    loginOk = true
                    break
                } else if (line.startsWith("A1 NO") || line.startsWith("A1 BAD")) {
                    errorDetail = line
                    break
                }
            }

            // Logout
            try {
                writer.write("A2 LOGOUT\r\n")
                writer.flush()
            } catch (_: Exception) {}

            if (loginOk) {
                Pair(true, "Połączono ze skrzynką ${config.user}!")
            } else {
                val msg = if (errorDetail.contains("Application-specific password", ignoreCase = true) ||
                    errorDetail.contains("Invalid credentials", ignoreCase = true) ||
                    errorDetail.contains("AUTHENTICATIONFAILED", ignoreCase = true)
                ) {
                    "Błąd logowania. Dla Gmail użyj Hasła do Aplikacji (App Password) z Google Security."
                } else {
                    "Błąd IMAP: $errorDetail"
                }
                Pair(false, msg)
            }
        } catch (e: Exception) {
            Log.e(TAG, "IMAP test error", e)
            val msg = e.localizedMessage ?: e.javaClass.simpleName
            Pair(false, "Błąd połączenia z ${config.host}:${config.port} ($msg)")
        } finally {
            try { socket?.close() } catch (_: Exception) {}
        }
    }

    suspend fun fetchRecentEmails(config: ImapConfig): Result<List<FetchedEmail>> = withContext(Dispatchers.IO) {
        if (config.user.isBlank() || config.pass.isBlank()) {
            return@withContext Result.failure(Exception("Brak skonfigurowanych danych poczty IMAP."))
        }

        var socket: SSLSocket? = null
        val results = mutableListOf<FetchedEmail>()

        try {
            val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
            socket = factory.createSocket(config.host, config.port) as SSLSocket
            socket.soTimeout = 25000

            val reader = BufferedReader(InputStreamReader(socket.inputStream, StandardCharsets.UTF_8))
            val writer = BufferedWriter(OutputStreamWriter(socket.outputStream, StandardCharsets.UTF_8))

            // 1. GREETING
            val greeting = reader.readLine() ?: ""
            if (!greeting.startsWith("* OK")) {
                return@withContext Result.failure(Exception("Błąd powitania serwera IMAP: $greeting"))
            }

            // 2. LOGIN
            writer.write("A1 LOGIN \"${config.user.replace("\"", "\\\"")}\" \"${config.pass.replace("\"", "\\\"")}\"\r\n")
            writer.flush()

            var loggedIn = false
            var loginErr = ""
            while (true) {
                val line = reader.readLine() ?: break
                if (line.startsWith("A1 OK")) {
                    loggedIn = true
                    break
                } else if (line.startsWith("A1 NO") || line.startsWith("A1 BAD")) {
                    loginErr = line
                    break
                }
            }

            if (!loggedIn) {
                return@withContext Result.failure(Exception("Nieudane logowanie IMAP: $loginErr"))
            }

            // 3. SELECT INBOX
            writer.write("A2 SELECT INBOX\r\n")
            writer.flush()
            while (true) {
                val line = reader.readLine() ?: break
                if (line.startsWith("A2 OK") || line.startsWith("A2 NO") || line.startsWith("A2 BAD")) break
            }

            // 4. SEARCH: Try UNSEEN first, if empty search ALL
            writer.write("A3 SEARCH UNSEEN\r\n")
            writer.flush()
            var searchLine = ""
            while (true) {
                val line = reader.readLine() ?: break
                if (line.startsWith("* SEARCH")) {
                    searchLine = line
                }
                if (line.startsWith("A3 OK") || line.startsWith("A3 NO") || line.startsWith("A3 BAD")) break
            }

            var ids = searchLine.removePrefix("* SEARCH").trim().split(" ").filter { it.isNotBlank() }
            if (ids.isEmpty()) {
                // Fetch latest ALL
                writer.write("A4 SEARCH ALL\r\n")
                writer.flush()
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.startsWith("* SEARCH")) {
                        searchLine = line
                    }
                    if (line.startsWith("A4 OK") || line.startsWith("A4 NO") || line.startsWith("A4 BAD")) break
                }
                ids = searchLine.removePrefix("* SEARCH").trim().split(" ").filter { it.isNotBlank() }
            }

            // Take latest N emails
            val targetIds = ids.takeLast(config.maxEmailsToFetch)

            for (id in targetIds) {
                val peekCmd = if (config.markAsRead) "BODY[]" else "BODY.PEEK[]"
                writer.write("A5 FETCH $id $peekCmd\r\n")
                writer.flush()

                val rawLines = mutableListOf<String>()
                var fetchFinished = false
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.startsWith("A5 OK") || line.startsWith("A5 NO") || line.startsWith("A5 BAD")) {
                        fetchFinished = true
                        break
                    }
                    rawLines.add(line)
                }

                if (fetchFinished && rawLines.isNotEmpty()) {
                    val parsed = parseRawEmailLines(id, rawLines)
                    val filter = config.subjectFilter.trim()
                    val matchesFilter = filter.isBlank() ||
                        parsed.subject.contains(filter, ignoreCase = true) ||
                        parsed.content.contains(filter, ignoreCase = true) ||
                        parsed.from.contains(filter, ignoreCase = true)

                    if (matchesFilter) {
                        results.add(parsed)
                    }
                }
            }

            // 5. LOGOUT
            try {
                writer.write("A6 LOGOUT\r\n")
                writer.flush()
            } catch (_: Exception) {}

            Result.success(results)
        } catch (e: Exception) {
            Log.e(TAG, "IMAP fetch error", e)
            Result.failure(e)
        } finally {
            try { socket?.close() } catch (_: Exception) {}
        }
    }

    private fun parseRawEmailLines(id: String, lines: List<String>): FetchedEmail {
        // First unfold header lines according to RFC 2822
        val unfoldedHeaders = mutableListOf<String>()
        var bodyStartIndex = lines.size
        var isHeader = true

        for (idx in lines.indices) {
            val line = lines[idx]
            if (isHeader) {
                if (line.isBlank()) {
                    isHeader = false
                    bodyStartIndex = idx + 1
                    break
                }
                if ((line.startsWith(" ") || line.startsWith("\t")) && unfoldedHeaders.isNotEmpty()) {
                    val last = unfoldedHeaders.removeAt(unfoldedHeaders.lastIndex)
                    unfoldedHeaders.add(last + " " + line.trim())
                } else {
                    unfoldedHeaders.add(line)
                }
            }
        }

        var subject = ""
        var from = ""
        var date = ""
        var contentType = "text/plain"
        var transferEncoding = ""

        for (hdr in unfoldedHeaders) {
            val colonIdx = hdr.indexOf(':')
            if (colonIdx == -1) continue
            val name = hdr.substring(0, colonIdx).trim().uppercase(Locale.getDefault())
            val value = hdr.substring(colonIdx + 1).trim()

            when (name) {
                "SUBJECT" -> subject = decodeMimeHeader(value)
                "FROM" -> from = decodeMimeHeader(value)
                "DATE" -> date = value
                "CONTENT-TYPE" -> contentType = value
                "CONTENT-TRANSFER-ENCODING" -> transferEncoding = value.lowercase(Locale.getDefault())
            }
        }

        val rawBodyLines = if (bodyStartIndex < lines.size) lines.subList(bodyStartIndex, lines.size) else emptyList()
        val extractedContent = parseMimeBody(rawBodyLines, contentType, transferEncoding)

        return FetchedEmail(
            id = id,
            subject = subject.ifBlank { "Awizacja paczek" },
            from = from,
            date = date,
            content = extractedContent
        )
    }

    private fun parseMimeBody(bodyLines: List<String>, contentType: String, mainTransferEncoding: String): String {
        val boundary = extractBoundary(contentType)
        if (boundary != null) {
            // Multipart message
            return parseMultipart(bodyLines, boundary)
        }

        // Single part message
        val rawBody = bodyLines.joinToString("\n")
        val charset = extractCharset(contentType)
        val decoded = decodePartContent(rawBody, mainTransferEncoding, charset)

        return if (contentType.contains("text/html", ignoreCase = true)) {
            convertHtmlToStructuredText(decoded)
        } else {
            decoded
        }
    }

    private fun parseMultipart(lines: List<String>, boundary: String): String {
        val fullText = StringBuilder()
        val delimiter = "--$boundary"
        val endDelimiter = "--$boundary--"

        val parts = mutableListOf<List<String>>()
        var currentPart = mutableListOf<String>()
        var inPart = false

        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed == delimiter || trimmed == endDelimiter) {
                if (inPart && currentPart.isNotEmpty()) {
                    parts.add(currentPart)
                    currentPart = mutableListOf()
                }
                if (trimmed == endDelimiter) break
                inPart = true
            } else if (inPart) {
                currentPart.add(line)
            }
        }

        for (partLines in parts) {
            var isPartHeader = true
            val partHeaders = mutableListOf<String>()
            val partBody = mutableListOf<String>()

            for (pLine in partLines) {
                if (isPartHeader) {
                    if (pLine.isBlank()) {
                        isPartHeader = false
                    } else {
                        if ((pLine.startsWith(" ") || pLine.startsWith("\t")) && partHeaders.isNotEmpty()) {
                            val last = partHeaders.removeAt(partHeaders.lastIndex)
                            partHeaders.add(last + " " + pLine.trim())
                        } else {
                            partHeaders.add(pLine)
                        }
                    }
                } else {
                    partBody.add(pLine)
                }
            }

            var partContentType = "text/plain"
            var partEncoding = ""
            var partDisposition = ""

            for (pHdr in partHeaders) {
                val colon = pHdr.indexOf(':')
                if (colon == -1) continue
                val name = pHdr.substring(0, colon).trim().uppercase(Locale.getDefault())
                val value = pHdr.substring(colon + 1).trim()
                if (name == "CONTENT-TYPE") partContentType = value
                if (name == "CONTENT-TRANSFER-ENCODING") partEncoding = value.lowercase(Locale.getDefault())
                if (name == "CONTENT-DISPOSITION") partDisposition = value
            }

            val filenameRaw = extractFilename(partContentType) ?: extractFilename(partDisposition)
            if (filenameRaw != null) {
                val filename = decodeMimeHeader(filenameRaw)
                fullText.append("[ZAŁĄCZNIK: ").append(filename).append("]\n")
            }

            // Check if subpart is nested multipart
            val subBoundary = extractBoundary(partContentType)
            if (subBoundary != null) {
                val subContent = parseMultipart(partBody, subBoundary)
                if (subContent.isNotBlank()) {
                    fullText.append(subContent).append("\n")
                }
            } else {
                val rawPartBody = partBody.joinToString("\n")
                val charset = extractCharset(partContentType)
                val decoded = decodePartContent(rawPartBody, partEncoding, charset)

                if (partContentType.contains("text/html", ignoreCase = true)) {
                    val htmlAsText = convertHtmlToStructuredText(decoded)
                    if (htmlAsText.isNotBlank()) {
                        fullText.append(htmlAsText).append("\n")
                    }
                } else if (partContentType.contains("text/plain", ignoreCase = true) ||
                    partContentType.contains("text/csv", ignoreCase = true) ||
                    partContentType.contains("text/tab-separated-values", ignoreCase = true) ||
                    partContentType.contains("application/csv", ignoreCase = true)
                ) {
                    if (decoded.isNotBlank()) {
                        fullText.append(decoded).append("\n")
                    }
                }
            }
        }

        return fullText.toString()
    }

    private fun extractBoundary(contentType: String): String? {
        val regex = Regex("boundary=[\"']?([^\"';\\s]+)[\"']?", RegexOption.IGNORE_CASE)
        val match = regex.find(contentType)
        return match?.groupValues?.get(1)
    }

    private fun extractFilename(headerValue: String): String? {
        val regex = Regex("(?:name|filename)=[\"']?([^\"';]+)[\"']?", RegexOption.IGNORE_CASE)
        val match = regex.find(headerValue)
        return match?.groupValues?.get(1)
    }

    private fun extractCharset(contentType: String): Charset {
        val regex = Regex("charset=[\"']?([^\"';\\s]+)[\"']?", RegexOption.IGNORE_CASE)
        val match = regex.find(contentType)
        val charsetName = match?.groupValues?.get(1)
        return if (!charsetName.isNullOrBlank()) {
            try {
                Charset.forName(charsetName)
            } catch (_: Exception) {
                StandardCharsets.UTF_8
            }
        } else {
            StandardCharsets.UTF_8
        }
    }

    private fun decodePartContent(raw: String, encoding: String, charset: Charset): String {
        return try {
            when {
                encoding.contains("base64") -> {
                    val clean = raw.replace(Regex("[^A-Za-z0-9+/=]"), "")
                    val bytes = Base64.decode(clean, Base64.DEFAULT)
                    String(bytes, charset)
                }
                encoding.contains("quoted-printable") -> {
                    decodeQuotedPrintable(raw, charset)
                }
                else -> {
                    raw
                }
            }
        } catch (_: Exception) {
            raw
        }
    }

    fun convertHtmlToStructuredText(html: String): String {
        var text = html
        // Remove style & script blocks
        text = text.replace(Regex("(?is)<style.*?>.*?</style>", RegexOption.DOT_MATCHES_ALL), "")
        text = text.replace(Regex("(?is)<script.*?>.*?</script>", RegexOption.DOT_MATCHES_ALL), "")

        // Convert table rows, div, paragraphs and break tags to newlines
        text = text.replace(Regex("(?i)</tr\\s*>"), "\n")
        text = text.replace(Regex("(?i)</p\\s*>"), "\n")
        text = text.replace(Regex("(?i)</div\\s*>"), "\n")
        text = text.replace(Regex("(?i)<br\\s*/?>"), "\n")

        // Convert table cells to spaces
        text = text.replace(Regex("(?i)</td\\s*>"), " ")
        text = text.replace(Regex("(?i)</th\\s*>"), " ")

        // Strip remaining HTML tags
        text = text.replace(Regex("<[^>]+>"), "")

        // Replace common HTML entities
        text = text.replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&#160;", " ")

        // Replace numeric entities &#123; and &#x1a;
        text = text.replace(Regex("&#(\\d+);")) { m ->
            val code = m.groupValues[1].toIntOrNull()
            if (code != null) code.toChar().toString() else m.value
        }
        text = text.replace(Regex("&#x([0-9a-fA-F]+);")) { m ->
            val code = m.groupValues[1].toIntOrNull(16)
            if (code != null) code.toChar().toString() else m.value
        }

        // Clean up excessive whitespace per line
        return text.lines().joinToString("\n") { it.trim() }.trim()
    }

    private fun decodeMimeHeader(text: String): String {
        return try {
            // Regex to find multiple RFC 2047 encoded-word blocks: =?charset?encoding?encoded_text?=
            val regex = Regex("=\\?([^?]+)\\?([BQbq])\\?([^?]+)\\?=")
            val sb = StringBuilder()
            var lastIdx = 0

            regex.findAll(text).forEach { match ->
                val start = match.range.first
                val end = match.range.last + 1
                if (start > lastIdx) {
                    val between = text.substring(lastIdx, start)
                    // If between only contains whitespace, drop it as per RFC 2047
                    if (between.isNotBlank() || lastIdx == 0) {
                        sb.append(between)
                    }
                }

                val charsetName = match.groupValues[1]
                val encoding = match.groupValues[2].uppercase(Locale.getDefault())
                val data = match.groupValues[3]

                val charset = try {
                    Charset.forName(charsetName)
                } catch (_: Exception) {
                    StandardCharsets.UTF_8
                }

                val decodedWord = if (encoding == "B") {
                    try {
                        val bytes = Base64.decode(data, Base64.DEFAULT)
                        String(bytes, charset)
                    } catch (_: Exception) {
                        match.value
                    }
                } else {
                    decodeQuotedPrintable(data.replace("_", " "), charset)
                }

                sb.append(decodedWord)
                lastIdx = end
            }

            if (lastIdx < text.length) {
                sb.append(text.substring(lastIdx))
            }

            if (sb.isEmpty()) text else sb.toString()
        } catch (_: Exception) {
            text
        }
    }

    private fun decodeQuotedPrintable(text: String, charset: Charset = StandardCharsets.UTF_8): String {
        return try {
            val out = ByteArrayOutputStream()
            var i = 0
            val bytes = text.toByteArray(StandardCharsets.ISO_8859_1)
            while (i < bytes.size) {
                val b = bytes[i]
                if (b == '='.code.toByte()) {
                    if (i + 2 < bytes.size) {
                        val next1 = bytes[i + 1]
                        val next2 = bytes[i + 2]
                        // Soft line break: =\r\n or =\n
                        if (next1 == '\r'.code.toByte() && next2 == '\n'.code.toByte()) {
                            i += 3
                            continue
                        }
                        val hex = String(byteArrayOf(next1, next2), StandardCharsets.US_ASCII)
                        val value = hex.toIntOrNull(16)
                        if (value != null) {
                            out.write(value)
                            i += 3
                            continue
                        }
                    } else if (i + 1 < bytes.size && bytes[i + 1] == '\n'.code.toByte()) {
                        // Soft line break: =\n
                        i += 2
                        continue
                    }
                }
                out.write(b.toInt())
                i++
            }
            out.toString(charset.name())
        } catch (_: Exception) {
            text
        }
    }
}

