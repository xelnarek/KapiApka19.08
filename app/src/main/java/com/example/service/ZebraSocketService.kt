package com.example.service

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.charset.Charset
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext

/**
 * Sparsowany stan drukarki Zebra ZM600 uzyskany z odpowiedzi ZPL `~HS` (Host Status Return).
 */
data class ZebraHostStatus(
    val isOnline: Boolean,
    val paperOut: Boolean = false,
    val paused: Boolean = false,
    val bufferFull: Boolean = false,
    val ramCorrupt: Boolean = false,
    val underTemp: Boolean = false,
    val overTemp: Boolean = false,
    val headUp: Boolean = false,
    val ribbonOut: Boolean = false,
    val summaryMessage: String,
    val rawLines: List<String> = emptyList()
) {
    val alerts: List<String>
        get() = buildList {
            if (paperOut) add("BRAK PAPIERU")
            if (ribbonOut) add("BRAK TAŚMY")
            if (headUp) add("OTWARTA GŁOWICA")
            if (paused) add("PAUZA")
            if (bufferFull) add("PEŁNY BUFOR")
            if (overTemp) add("PRZEGRZANIE GŁOWICY")
            if (underTemp) add("ZA NISKA TEMP.")
            if (ramCorrupt) add("BŁĄD PAMIĘCI RAM")
        }

    val hasBlockingAlert: Boolean
        get() = paperOut || headUp || ribbonOut || paused || overTemp
}

/**
 * Wynik transmisji zadania druku RAW ZPL przez gniazdo TCP/IP (domyślnie port 9100).
 */
data class ZebraPrintJobResult(
    val ip: String,
    val port: Int,
    val bytesSent: Int,
    val durationMs: Long,
    val encodingName: String,
    val attempts: Int
)

/**
 * Dedykowany serwis sieciowy oparty o Kotlin Coroutines (`Dispatchers.IO`) do komunikacji RAW TCP/IP
 * (port 9100 — JetDirect / Raw Socket) z przemysłową drukarką etykiet Zebra ZM600.
 *
 * Zapewnia:
 * - Kolejkowanie zadań per adres `ip:port` przez `Mutex`, aby równoległe druki nie przeplatały strumieni ZPL.
 * - Strumieniową wysyłkę w paczkach po 4 KB z kontrolą anulowania korutyny (`ensureActive()`) i `shutdownOutput()`.
 * - Diagnostykę `~HS` (Host Status) wykrywającą brak etykiet, otwartą głowicę, brak kalki lub pauzę.
 * - Automatyczną ponowną próbę przy przejściowych błędach gniazda TCP.
 */
object ZebraSocketService {

    const val DEFAULT_PORT = 9100
    const val DEFAULT_CONNECT_TIMEOUT_MS = 3200
    const val DEFAULT_READ_TIMEOUT_MS = 1800
    private const val WRITE_CHUNK_BYTES = 4096

    private val endpointLocks = ConcurrentHashMap<String, Mutex>()

    private fun mutexFor(ip: String, port: Int): Mutex {
        return endpointLocks.computeIfAbsent("$ip:$port") { Mutex() }
    }

    /**
     * Wysyła gotowy ciąg komend ZPL II bezpośrednio na port TCP 9100 drukarki Zebra ZM600.
     */
    suspend fun sendZpl(
        ip: String,
        port: Int = DEFAULT_PORT,
        zpl: String,
        useUtf8Polish: Boolean = true,
        connectTimeoutMs: Int = DEFAULT_CONNECT_TIMEOUT_MS,
        readTimeoutMs: Int = DEFAULT_READ_TIMEOUT_MS,
        maxRetries: Int = 1,
        verifyHostStatusFirst: Boolean = false,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO
    ): Result<ZebraPrintJobResult> {
        val cleanIp = ip.trim()
        if (cleanIp.isBlank()) {
            return Result.failure(IllegalArgumentException("Skonfiguruj adres IP drukarki Zebra ZM600"))
        }
        if (port !in 1..65535) {
            return Result.failure(IllegalArgumentException("Nieprawidłowy numer portu TCP: $port (wymagane 1–65535)"))
        }
        if (zpl.isBlank()) {
            return Result.failure(IllegalArgumentException("Pusty kod etykiety ZPL"))
        }

        val charset: Charset = if (useUtf8Polish) Charsets.UTF_8 else Charsets.US_ASCII
        val preparedZpl = if (useUtf8Polish) zpl else ZebraZplService.transliteratePolishAscii(zpl)
        val payload = preparedZpl.toByteArray(charset)

        return mutexFor(cleanIp, port).withLock {
            withContext(ioDispatcher) {
                if (verifyHostStatusFirst) {
                    val statusRes = executeHostStatusQuery(cleanIp, port, connectTimeoutMs, readTimeoutMs)
                    val hostStatus = statusRes.getOrNull()
                    if (hostStatus != null && hostStatus.hasBlockingAlert) {
                        return@withContext Result.failure(
                            IllegalStateException("Drukarka zgłasza błąd przed drukiem: ${hostStatus.alerts.joinToString(", ")}")
                        )
                    }
                }

                val totalAttempts = 1 + maxRetries.coerceIn(0, 2)
                var lastError: Throwable? = null
                val startNs = System.nanoTime()

                for (attempt in 1..totalAttempts) {
                    coroutineContext.ensureActive()
                    try {
                        streamBytesOverSocket(
                            ip = cleanIp,
                            port = port,
                            payload = payload,
                            connectTimeoutMs = connectTimeoutMs,
                            readTimeoutMs = readTimeoutMs
                        )
                        val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                        return@withContext Result.success(
                            ZebraPrintJobResult(
                                ip = cleanIp,
                                port = port,
                                bytesSent = payload.size,
                                durationMs = elapsedMs,
                                encodingName = charset.name(),
                                attempts = attempt
                            )
                        )
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: IOException) {
                        lastError = e
                        if (attempt < totalAttempts) {
                            delay(250L * attempt)
                        }
                    } catch (t: Throwable) {
                        lastError = t
                        break
                    }
                }

                val reason = lastError?.message?.takeIf { it.isNotBlank() } ?: "brak połączenia"
                Result.failure(IOException("Błąd wysyłki TCP ($cleanIp:$port): $reason", lastError))
            }
        }
    }

    /**
     * Wysyła zapytanie diagnostyczne `~HS` (Host Status) do Zebra ZM600 przez port TCP 9100
     * i zwraca szczegółowy raport gotowości drukarki.
     */
    suspend fun queryHostStatus(
        ip: String,
        port: Int = DEFAULT_PORT,
        connectTimeoutMs: Int = DEFAULT_CONNECT_TIMEOUT_MS,
        readTimeoutMs: Int = DEFAULT_READ_TIMEOUT_MS,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO
    ): Result<ZebraHostStatus> {
        val cleanIp = ip.trim()
        if (cleanIp.isBlank()) {
            return Result.failure(IllegalArgumentException("Podaj poprawny adres IP drukarki Zebra"))
        }
        if (port !in 1..65535) {
            return Result.failure(IllegalArgumentException("Nieprawidłowy numer portu TCP: $port"))
        }

        return mutexFor(cleanIp, port).withLock {
            withContext(ioDispatcher) {
                executeHostStatusQuery(cleanIp, port, connectTimeoutMs, readTimeoutMs)
            }
        }
    }

    /**
     * Szybki test otwarcia portu TCP 9100 bez wysyłania komend druku.
     */
    suspend fun isPrinterReachable(
        ip: String,
        port: Int = DEFAULT_PORT,
        timeoutMs: Int = 1500,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO
    ): Boolean {
        val cleanIp = ip.trim()
        if (cleanIp.isBlank() || port !in 1..65535) return false
        return withContext(ioDispatcher) {
            try {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(cleanIp, port), timeoutMs.coerceAtLeast(300))
                    true
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                false
            }
        }
    }

    private suspend fun streamBytesOverSocket(
        ip: String,
        port: Int,
        payload: ByteArray,
        connectTimeoutMs: Int,
        readTimeoutMs: Int
    ) {
        Socket().use { socket ->
            socket.tcpNoDelay = true
            socket.soTimeout = readTimeoutMs
            socket.connect(InetSocketAddress(ip, port), connectTimeoutMs)
            val out = socket.getOutputStream()

            var offset = 0
            while (offset < payload.size) {
                coroutineContext.ensureActive()
                val chunk = minOf(WRITE_CHUNK_BYTES, payload.size - offset)
                out.write(payload, offset, chunk)
                offset += chunk
            }
            out.flush()
            // Zamknij stronę zapisu, aby serwer wydruku Zebra natychmiast rozpoznał koniec zadania RAW
            try {
                socket.shutdownOutput()
            } catch (_: Throwable) {
                // Ignoruj na gniazdach nieobsługujących half-close
            }
        }
    }

    private fun executeHostStatusQuery(
        ip: String,
        port: Int,
        connectTimeoutMs: Int,
        readTimeoutMs: Int
    ): Result<ZebraHostStatus> {
        return try {
            Socket().use { socket ->
                socket.tcpNoDelay = true
                socket.soTimeout = readTimeoutMs
                socket.connect(InetSocketAddress(ip, port), connectTimeoutMs)

                val out = socket.getOutputStream()
                out.write("~HS\r\n".toByteArray(Charsets.US_ASCII))
                out.flush()

                val statusLines = mutableListOf<String>()
                try {
                    val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.US_ASCII))
                    repeat(3) {
                        val line = reader.readLine()
                        if (!line.isNullOrBlank()) {
                            statusLines.add(line.trim())
                        }
                    }
                } catch (_: SocketTimeoutException) {
                    // Starsze firmware / niektóre print-serwery akceptują połączenie 9100 bez zwrotu ~HS
                } catch (_: IOException) {
                    // Bezpieczne zakończenie odczytu gdy strumień został zamknięty po odpowiedzi
                }

                Result.success(parseHostStatus(statusLines))
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(
                IOException(
                    "Nie udało się połączyć z $ip:$port (${t.message ?: "brak odpowiedzi"})",
                    t
                )
            )
        }
    }

    internal fun parseHostStatus(lines: List<String>): ZebraHostStatus {
        if (lines.isEmpty()) {
            return ZebraHostStatus(
                isOnline = true,
                summaryMessage = "Połączono z portem 9100 (gotowa do przyjęcia ZPL)",
                rawLines = emptyList()
            )
        }

        val cleanLine1 = lines[0].replace("\u0002", "").replace("\u0003", "")
        val parts1 = cleanLine1.split(",")
        val cleanLine2 = lines.getOrNull(1)?.replace("\u0002", "")?.replace("\u0003", "").orEmpty()
        val parts2 = if (cleanLine2.isNotBlank()) cleanLine2.split(",") else emptyList()

        if (parts1.size >= 8) {
            val paperOut = parts1[1].trim() == "1"
            val paused = parts1[2].trim() == "1"
            val bufferFull = parts1.getOrNull(5)?.trim() == "1"
            val ramCorrupt = parts1.getOrNull(7)?.trim() == "1"
            val underTemp = parts1.getOrNull(8)?.trim() == "1"
            val overTemp = parts1.getOrNull(9)?.trim() == "1"
            val headUp = parts1.getOrNull(10)?.trim() == "1" || parts2.getOrNull(2)?.trim() == "1"
            val ribbonOut = parts2.getOrNull(3)?.trim() == "1"

            val tempStatus = ZebraHostStatus(
                isOnline = true,
                paperOut = paperOut,
                paused = paused,
                bufferFull = bufferFull,
                ramCorrupt = ramCorrupt,
                underTemp = underTemp,
                overTemp = overTemp,
                headUp = headUp,
                ribbonOut = ribbonOut,
                summaryMessage = "",
                rawLines = lines
            )
            val alerts = tempStatus.alerts
            val summary = if (alerts.isEmpty()) {
                "Zebra ZM600 ONLINE • Papier OK • Gotowa do druku"
            } else {
                "Połączono, ale uwaga: ${alerts.joinToString(", ")}"
            }
            return tempStatus.copy(summaryMessage = summary)
        }

        return ZebraHostStatus(
            isOnline = true,
            summaryMessage = "Zebra ZM600 ONLINE (${lines.first().take(42)})",
            rawLines = lines
        )
    }
}
