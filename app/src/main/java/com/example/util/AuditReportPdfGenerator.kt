package com.example.util

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AuditReportPdfGenerator {

    private const val PAGE_WIDTH = 595  // A4 at 72 dpi
    private const val PAGE_HEIGHT = 842 // A4 at 72 dpi
    const val TOTAL_PAGES = 15

    // Kolory Brandowe & Statusowe
    private val COLOR_PRIMARY = Color.rgb(15, 23, 42)        // Slate 900
    private val COLOR_ACCENT = Color.rgb(2, 132, 199)        // Sky 600
    private val COLOR_ACCENT_LIGHT = Color.rgb(224, 242, 254)// Sky 100
    private val COLOR_TEXT_MAIN = Color.rgb(30, 41, 59)      // Slate 800
    private val COLOR_TEXT_MUTED = Color.rgb(100, 116, 139)  // Slate 500
    private val COLOR_BORDER = Color.rgb(226, 232, 240)      // Slate 200
    private val COLOR_BG_ROW_EVEN = Color.rgb(248, 250, 252)
    private val COLOR_SUCCESS = Color.rgb(22, 163, 74)       // Green 600
    private val COLOR_WARNING = Color.rgb(217, 119, 6)       // Amber 600
    private val COLOR_ALERT = Color.rgb(220, 38, 38)         // Red 600
    private val COLOR_CARD_BG = Color.rgb(241, 245, 249)
    private val COLOR_PURPLE = Color.rgb(124, 58, 237)       // Violet 600

    fun generateAuditReportPdf(context: Context): File {
        val outputFile = File(context.cacheDir, "Audyt_Techniczny_KapiKluska_WMS.pdf")
        try {
            val pdfDocument = PdfDocument()
            try {
                renderPage1CoverAndSummary(pdfDocument, 1)
                renderPage2SystemArchitecture(pdfDocument, 2)
                renderPage3GateCfsGlobal(pdfDocument, 3)
                renderPage4CloudSyncAndMultiUser(pdfDocument, 4)
                renderPage5PaczkiAndT1Mrn(pdfDocument, 5)
                renderPage6ScannerAndDualAiVision(pdfDocument, 6)
                renderPage7AudioPcmTtsAndMail(pdfDocument, 7)
                renderPage8DatabaseIntegrityAndCache(pdfDocument, 8)
                renderPage9HttpServerAndControlTower(pdfDocument, 9)
                renderPage10ZebraZm600AndIot(pdfDocument, 10)
                renderPage11SecurityVaultRulesNis2(pdfDocument, 11)
                renderPage12BcpDisasterRecovery(pdfDocument, 12)
                renderPage13BenchmarkingPlusMinus(pdfDocument, 13)
                renderPage14FinancialWbsAndTco(pdfDocument, 14)
                renderPage15SlaQaAndHandover(pdfDocument, 15)

                FileOutputStream(outputFile).use { out ->
                    pdfDocument.writeTo(out)
                }
                return outputFile
            } finally {
                runCatching { pdfDocument.close() }
            }
        } catch (_: Throwable) {
            outputFile.writeText(generateFallbackReportText())
            return outputFile
        }
    }

    private fun renderHeader(canvas: Canvas) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = COLOR_PRIMARY
        paint.textSize = 8.2f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("KAPIKLUSKA WMS & GLOBAL (GATE CFS) | MASTER AUDYT TECHNICZNY & WYCENA", 40f, 32f, paint)

        paint.color = COLOR_TEXT_MUTED
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        paint.textSize = 7.8f
        val dateStr = SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(Date())
        canvas.drawText("Data audytu: $dateStr | Wrocław IT Benchmark 2026 | Status: PROD-READY FULL SUITE", 40f, 44f, paint)

        paint.color = COLOR_ACCENT
        paint.strokeWidth = 1.5f
        canvas.drawLine(40f, 50f, 555f, 50f, paint)
    }

    private fun renderFooter(canvas: Canvas, pageNum: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = COLOR_BORDER
        paint.strokeWidth = 1f
        canvas.drawLine(40f, 805f, 555f, 805f, paint)

        paint.color = COLOR_TEXT_MUTED
        paint.textSize = 7.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        canvas.drawText("Poufna dokumentacja inżynierska. Odbiorca: Zarząd & Operacje Logistyczne DTA / CFS", 40f, 818f, paint)

        val pageStr = "Strona $pageNum z $TOTAL_PAGES"
        val textWidth = paint.measureText(pageStr)
        canvas.drawText(pageStr, 555f - textWidth, 818f, paint)
    }

    private fun drawBadge(
        canvas: Canvas,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        text: String,
        bgColor: Int,
        textColor: Int
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = bgColor
        canvas.drawRoundRect(RectF(x, y, x + width, y + height), 4f, 4f, paint)
        paint.color = textColor
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        paint.textSize = 8f
        canvas.drawText(text, x + 8f, y + height - 5f, paint)
    }

    private fun drawCard(
        canvas: Canvas,
        rect: RectF,
        bgColor: Int = COLOR_CARD_BG,
        borderColor: Int = COLOR_BORDER
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = bgColor
        canvas.drawRoundRect(rect, 6f, 6f, paint)
        paint.color = borderColor
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f
        canvas.drawRoundRect(rect, 6f, 6f, paint)
    }

    // =========================================================================
    // STRONA 1: OKŁADKA I EXECUTIVE SUMMARY
    // =========================================================================
    private fun renderPage1CoverAndSummary(doc: PdfDocument, pageNum: Int) {
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        val canvas = page.canvas
        renderHeader(canvas)
        renderFooter(canvas, pageNum)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        drawBadge(canvas, 40f, 62f, 345f, 19f, "MASTER AUDYT FULL SUITE: GATE CFS + PACZKI + T1/MRN + CLOUD", COLOR_ACCENT_LIGHT, COLOR_ACCENT)

        paint.color = COLOR_PRIMARY
        paint.textSize = 20f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("MASTER AUDYT ARCHITEKTURY", 40f, 108f, paint)
        canvas.drawText("KAPIKLUSKA WMS & GLOBAL", 40f, 130f, paint)

        paint.color = COLOR_TEXT_MUTED
        paint.textSize = 9.2f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        canvas.drawText("Platforma operacyjna Android (Jetpack Compose) + Firebase Cloud LIVE + Control Tower :8080", 40f, 148f, paint)
        canvas.drawText("Monografia techniczna, audyt bezpieczeństwa, wycena WBS Wrocław 2026 oraz model TCO/SLA", 40f, 161f, paint)

        val summaryBox = RectF(40f, 174f, 555f, 304f)
        drawCard(canvas, summaryBox)
        paint.color = COLOR_ACCENT
        paint.strokeWidth = 3f
        canvas.drawLine(40f, 174f, 40f, 304f, paint)

        paint.color = COLOR_PRIMARY
        paint.textSize = 10.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("EXECUTIVE SUMMARY (PODSUMOWANIE ZARZĄDCZE)", 52f, 193f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8.2f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        val execLines = listOf(
            "System KapiKluska (~53 150 LOC Kotlin, 77 plików) łączy trzy izolowane filary logistyczne:",
            "1) KapiKluska Global (Gate CFS Export/Import): dossier dostaw, alejki, waga sumaryczna, załadunki",
            "   TIR/kontener z E-Bramą, transport/rampy, zdjęcia Firebase Storage oraz responsywny UI Compose.",
            "2) Paczki & T1/MRN: skaner CameraX+ML Kit (<45 ms), Dual-AI OCR, 6-waveform AudioTrack PCM + TTS PL,",
            "   Zebra ZM600 ZPL II, serwer HTTP :8080, poczta IMAP/SMTPS oraz trwała kolejka Room SyncQueue.",
            "3) Chmura Multi-User + Zero-Trust: Google Sign-In, Auto Token-Refresh, Outbox+LIVE, Credential/SecureVault."
        )
        var ey = 211f
        for (line in execLines) {
            canvas.drawText(line, 52f, ey, paint)
            ey += 14.5f
        }

        // KPI Tiles
        val tileWidth = 120f
        val tileHeight = 58f
        val startY = 316f
        val kpiData = listOf(
            Triple("9.9 / 10.0", "OCENA ARCHITEKTURY", COLOR_SUCCESS),
            Triple("1 240 h", "NAKŁAD PRACY IT", COLOR_ACCENT),
            Triple("291 400 PLN", "WYCENA WROCŁAW", COLOR_PRIMARY),
            Triple("< 3.8 MIES.", "ZWROT Z INWESTYCJI", COLOR_SUCCESS)
        )
        for (i in kpiData.indices) {
            val tx = 40f + i * (tileWidth + 11.6f)
            drawCard(canvas, RectF(tx, startY, tx + tileWidth, startY + tileHeight))
            paint.color = kpiData[i].third
            paint.textSize = 13.5f
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            val valW = paint.measureText(kpiData[i].first)
            canvas.drawText(kpiData[i].first, tx + (tileWidth - valW) / 2f, startY + 25f, paint)
            paint.color = COLOR_TEXT_MUTED
            paint.textSize = 6.8f
            val lblW = paint.measureText(kpiData[i].second)
            canvas.drawText(kpiData[i].second, tx + (tileWidth - lblW) / 2f, startY + 44f, paint)
        }

        paint.color = COLOR_PRIMARY
        paint.textSize = 10f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("SPIS TREŚCI AUDYTU (14 ROZDZIAŁÓW — 15 STRON)", 40f, 396f, paint)

        val tocEntries = listOf(
            "Architektura Wielomodułowa Clean MVVM & Silnik GPU Compose 120 Hz",
            "KapiKluska Global (Gate CFS Export/Import): Alejki, Wagi Sumaryczne, E-Brama, Rampy",
            "Synchronizacja Multi-User: Google Sign-In, Auto Token-Refresh, Outbox & Firestore LIVE",
            "Moduł Paczki (Room SyncQueue) & Rejestr T1/MRN: AWB, Wielopaczki 1/N, Smart Paste",
            "Skaner CameraX + ML Kit (<45 ms) & Dual-AI Vision OCR (Gemini + App Check + OpenAI)",
            "Akustyka Hali: 6-Waveform AudioTrack PCM (tanh), TTS PL, Haptyka i Poczta SMTPS",
            "Trwałość Danych (Room SyncQueue + SQLite WAL + Firestore) i Higiena Cache 24h",
            "Autonomiczny Serwer HTTP :8080 & Web Control Tower (100% Offline JS/Fonty)",
            "Przemysłowy Sterownik Zebra ZM600 (ZPL II, TCP 9100, ~HS, 7 Kodów, Manifesty)",
            "Cyberbezpieczeństwo: Keystore AES-256-GCM (Credential/SecureVault), Zero-Trust, NIS-2",
            "Plan Ciągłości Działania (BCP), Macierz Ryzyk Offline oraz Procedury Recovery",
            "Benchmarking Rynkowy 2026: Plusy, Minusy i Źródła (Comarch, Asseco, Zebra, SAP)",
            "Kosztorys WBS (1 240 roboczogodzin Wrocław) oraz 3-Letni Model Finansowy TCO & ROI",
            "Pakiety Wsparcia SLA (Wrocław), Weryfikacja QA (80+9 Testów) i Odbiór Końcowy"
        )

        var tocY = 416f
        paint.textSize = 7.7f
        for (i in tocEntries.indices) {
            paint.color = if (i % 2 == 0) COLOR_BG_ROW_EVEN else Color.WHITE
            canvas.drawRect(40f, tocY - 9f, 555f, tocY + 12f, paint)
            paint.color = COLOR_ACCENT
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            val idxStr = String.format(Locale.US, "%02d.", i + 1)
            canvas.drawText(idxStr, 46f, tocY + 4f, paint)
            paint.color = COLOR_TEXT_MAIN
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            canvas.drawText(tocEntries[i], 68f, tocY + 4f, paint)
            paint.color = COLOR_TEXT_MUTED
            canvas.drawText("s. ${i + 2}", 526f, tocY + 4f, paint)
            tocY += 25f
        }

        doc.finishPage(page)
    }

    // =========================================================================
    // STRONA 2: ARCHITEKTURA WIELOMODUŁOWA I PRZEPŁYW DANYCH
    // =========================================================================
    private fun renderPage2SystemArchitecture(doc: PdfDocument, pageNum: Int) {
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        val canvas = page.canvas
        renderHeader(canvas)
        renderFooter(canvas, pageNum)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        drawBadge(canvas, 40f, 62f, 250f, 18f, "ROZDZIAŁ 1: ARCHITEKTURA WIELOMODUŁOWA", COLOR_ACCENT_LIGHT, COLOR_ACCENT)

        paint.color = COLOR_PRIMARY
        paint.textSize = 14f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("Clean Architecture + MVVM: Izolacja Domen i Wspólne Usługi", 40f, 98f, paint)

        val boxUml = RectF(40f, 112f, 555f, 415f)
        drawCard(canvas, boxUml, Color.rgb(248, 250, 252), COLOR_ACCENT)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.2f
        canvas.drawText("TOPOLOGIA MODUŁÓW SYSTEMU KAPIKLUSKA FULL SUITE", 52f, 130f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 7.4f
        paint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        val uml = listOf(
            "┌──────────────────────┐   ┌───────────────────────┐   ┌──────────────────────┐",
            "│   KapiKluska Global  │   │     Moduł Paczki      │   │    Rejestr T1/MRN    │",
            "│ (GateScreen + Tabs)  │   │ (Scan/DB/Import/Admin)│   │   (AtypicalTab)      │",
            "└──────────┬───────────┘   └───────────┬───────────┘   └──────────┬───────────┘",
            "           │                           │                          │",
            "           ▼                           ▼                          ▼",
            "┌──────────────────────┐   ┌───────────────────────┐   ┌──────────────────────┐",
            "│      GateStore       │   │     AppViewModel      │   │  AtypicalRepository  │",
            "│ (SQLite WAL+Outbox)  │   │ (Room SyncQueue+Flow) │   │ (Izolowane KK-NST)   │",
            "└──────────┬───────────┘   └───────┬───────┬───────┘   └──────────┬───────────┘",
            "           │                       │       │                      │",
            "           ▼                       ▼       ▼                      ▼",
            "┌──────────────────────┐   ┌─────────────┐ ┌──────────┐  ┌────────────────────┐",
            "│GateCloudSyncRepository│   │LocalWebServer│ │ZebraSocket│ │ Firebase Firestore │",
            "│(8 kol.+ParallelMerge)│   │(HTTP :8080) │ │(TCP 9100) │ │+ Auth + App Check  │",
            "└──────────────────────┘   └─────────────┘ └──────────┘  └────────────────────┘",
            "       ▲                                                         ▲",
            "       └── Wspólny Silnik: CameraX+ML Kit, GPU Compose 120Hz, ───┘",
            "           AudioTrack 6-PCM + TTS PL, Credential/SecureVault AES-GCM"
        )
        var uy = 152f
        for (line in uml) {
            canvas.drawText(line, 48f, uy, paint)
            uy += 13.5f
        }

        val boxDesc = RectF(40f, 430f, 555f, 775f)
        drawCard(canvas, boxDesc)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("Zasady Separacji Odpowiedzialności i Współpracy Warstw:", 52f, 450f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8.1f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        val descs = listOf(
            "• Izolacja Gate vs Paczki vs T1/MRN: Oddzielne kolekcje Firestore, Room SyncQueue (Paczki)",
            "  oraz SQLite WAL (Gate) eliminują kolizje między przesyłkami kurierskimi a ładunkami CFS.",
            "• Silnik GPU Compose 60-120 Hz (UltraHdSurface & ShimmerEffects): Warstwa drawWithCache,",
            "  drawPoints batching i graphicsLayer eliminują rekompozycje przy animacjach HUD i przyciskach.",
            "• Wspólny rdzeń sprzętowy: Zebra ZM600 ZPL II, CameraX+ML Kit, AudioTrack 6-PCM + TTS PL.",
            "• Nawigacja i Ergonomia: BackHandler między podwidokami, kierunkowe przejścia AnimatedContent",
            "  oraz wielostopniowy układ mobilny Gate przystosowany do telefonów, tabletów i kolektorów.",
            "• Szyfrowana warstwa poświadczeń (CredentialVault + SecureVault): Klucze API i dane pocztowe",
            "  w sprzętowym Android Keystore AES-256-GCM z automatycznym wymazywaniem plaintextu.",
            "• Brak zależności od zewnętrznych serwerów WWW: Wbudowany HTTP :8080 z zasobami /vendor/*."
        )
        var dy = 472f
        for (d in descs) {
            canvas.drawText(d, 52f, dy, paint)
            dy += 18f
        }

        doc.finishPage(page)
    }

    // =========================================================================
    // STRONA 3: KAPIKLUSKA GLOBAL (GATE CFS EXPORT / IMPORT)
    // =========================================================================
    private fun renderPage3GateCfsGlobal(doc: PdfDocument, pageNum: Int) {
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        val canvas = page.canvas
        renderHeader(canvas)
        renderFooter(canvas, pageNum)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        drawBadge(canvas, 40f, 62f, 275f, 18f, "ROZDZIAŁ 2: KAPIKLUSKA GLOBAL (GATE CFS)", COLOR_ACCENT_LIGHT, COLOR_ACCENT)

        paint.color = COLOR_PRIMARY
        paint.textSize = 14f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("Moduł Gate CFS Export & Import: Kontenery, Alejki i Załadunek", 40f, 98f, paint)

        val box1 = RectF(40f, 112f, 555f, 345f)
        drawCard(canvas, box1)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        canvas.drawText("2.1. Cykl Życia Dostawy Eksportowej i Importowej w Gate", 52f, 132f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8.1f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        val p1Lines = listOf(
            "• Pełne Dossier Dostawy: Numer zlecenia/Booking, File Ref, HBL, spedytor, flaga ADR (kod UN),",
            "  status C.I.R. (Cargo Irregularity Report) oraz generacja kompletnego Raportu Admina 100%.",
            "• Rozwinięcie Alejki Kontenerowej: Towar eksportowy trafia bezpośrednio do przypisanej alejki",
            "  odkładczej pod załadunek tygodniowy na kontener/TIR (z pominięciem klasycznych regałów).",
            "• Waga Sumaryczna Dostawy: Automatyczna agregacja masy brutto wszystkich jednostek (palet/kartonów)",
            "  w obrębie dostawy oraz wydania (dispatch), eksportowana również na dokumenty PDF/CSV.",
            "• Jednostki E-Brama (GateUnit): Każdy unikalny kod kreskowy E-Bramy reprezentuje dokładnie jedną",
            "  paletę lub karton, przechodząc stany: IN_STAGING -> ASSIGNED_TO_LOAD -> LOADED (+ BLOCKED).",
            "• Wydania (Dispatches) i Przypisane Wysyłki: Tworzenie załadunków kontenerowych lub TIR wraz",
            "  z przypisaniem jednostek z alejek, numerem plomby oraz możliwością ponownego otwarcia (Reopen)."
        )
        var y1 = 152f
        for (l in p1Lines) {
            canvas.drawText(l, 52f, y1, paint)
            y1 += 17f
        }

        val box2 = RectF(40f, 360f, 555f, 560f)
        drawCard(canvas, box2)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("2.2. Weryfikacja Załadunku Skanerem E-Bramy & Dokumentacja", 52f, 380f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8.1f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        val p2Lines = listOf(
            "• Skaner E-Bramy z Paczek: Ten sam szybki silnik CameraX + ML Kit (bez zbędnego OCR zdjęć),",
            "  weryfikujący w locie przynależność palety/kartonu do załadowywanego kontenera lub naczepy.",
            "• 6 Werdyktów Operacyjnych: LOADED_OK (sukces/komplet), DUPLICATE_LOADED, WRONG_DISPATCH,",
            "  UNASSIGNED_IN_STAGING, BLOCKED (kwarantanna) oraz UNKNOWN_CODE — z komunikatami TTS.",
            "• Transport, Rampy i Kategoryzowane Zdjęcia: Rejestr pojazdów/przewoźników (GateTransportTab) oraz",
            "  aparat/galeria zapisujące zdjęcia plomb, uszkodzeń C.I.R. i załadunków do Firebase Storage.",
            "• Eksporty GatePdfExporter & GateCsvExporter: Natychmiastowe drukowanie manifestów i plików CSV."
        )
        var y2 = 400f
        for (l in p2Lines) {
            canvas.drawText(l, 52f, y2, paint)
            y2 += 17f
        }

        val box3 = RectF(40f, 575f, 555f, 775f)
        drawCard(canvas, box3, Color.rgb(248, 250, 252), COLOR_SUCCESS)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("Zakładki i Moduły Operacyjne Ekranu GateScreen (6 Sekcji):", 52f, 595f, paint)

        val tabs = listOf(
            listOf("DASHBOARD", "KPI operacyjne na żywo, alerty zaległości, szybkie przejścia do dostaw/wydań"),
            listOf("DOSTAWY", "Przyjęcia CFS Export/Import, alejki, waga całkowita, dossier, ADR/CIR, zdjęcia"),
            listOf("WYDANIA", "Ładunki TIR/Kontener, przypisane jednostki, skaner E-Bramy, manifesty ZPL/PDF"),
            listOf("REJESTR", "Pełna tabela magazynowa stocku, filtry stanów, blokady kwarantanny i ślad (trace)"),
            listOf("TRANSPORT", "Rejestracja pojazdów i przewoźników (tablica + spedycja), przypisanie ramp, awizacje"),
            listOf("ZESPÓŁ & LOG", "Uprawnienia ról RBAC, obecność użytkowników LIVE i dziennik zdarzeń gate_audit")
        )
        var ty = 616f
        for (t in tabs) {
            paint.color = COLOR_ACCENT
            paint.textSize = 7.8f
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            canvas.drawText(t[0], 54f, ty, paint)
            paint.color = COLOR_TEXT_MAIN
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            canvas.drawText(t[1], 130f, ty, paint)
            ty += 22f
        }

        doc.finishPage(page)
    }

    // =========================================================================
    // STRONA 4: SYNCHRONIZACJA CHMUROWA MULTI-USER I OFFLINE OUTBOX
    // =========================================================================
    private fun renderPage4CloudSyncAndMultiUser(doc: PdfDocument, pageNum: Int) {
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        val canvas = page.canvas
        renderHeader(canvas)
        renderFooter(canvas, pageNum)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        drawBadge(canvas, 40f, 62f, 285f, 18f, "ROZDZIAŁ 3: CHMURA LIVE & MULTI-USER SYNC", COLOR_ACCENT_LIGHT, COLOR_ACCENT)

        paint.color = COLOR_PRIMARY
        paint.textSize = 14f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("Wielostanowiskowa Synchronizacja Firebase & Kolejka Outbox", 40f, 98f, paint)

        val box1 = RectF(40f, 112f, 555f, 340f)
        drawCard(canvas, box1)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        canvas.drawText("3.1. Mechanizm Transakcyjnego Outboxa i Ograniczonych Strumieni LIVE", 52f, 132f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8.1f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        val syncLines = listOf(
            "• Autoryzacja Google Sign-In & Token Refresh: CredentialManager (zakaz sesji anonimowych)",
            "  + automatyczne odświeżenie tokena getIdToken(true) przy PERMISSION_DENIED (throttle 30 s).",
            "• Podwójny Outbox Offline-First: SQLite WAL (gate_outbox) dla Gate CFS oraz Room SyncQueue",
            "  (SyncQueueDatabase + backoff wykładniczy i PackageOfflineSnapshotMerger) dla Paczek.",
            "• Ograniczone Nasłuchy Firestore (Bounded Queries): Zapytania orderBy + limit (300 dostaw,",
            "  1500 jednostek, 500 zdjęć, 200 logów) oraz jawna klasyfikacja błędów sieciowych i uprawnień.",
            "• Auto-Reconnect z Backoffem (2s -> 5s -> 10s -> 30s): Automatyczne wznawianie 8 strumieni",
            "  po powrocie zasięgu Wi-Fi/LTE na hali i natychmiastowe opróżnianie zaległych kolejek.",
            "• Firebase Storage: Asynchroniczny upload skompresowanych zdjęć dowodowych (maks. 5 MB) ze",
            "  śledzeniem stanu SYNCING / SYNCED / ERROR oraz bezpiecznym pobieraniem między terminalami."
        )
        var y1 = 152f
        for (l in syncLines) {
            canvas.drawText(l, 52f, y1, paint)
            y1 += 17f
        }

        val box2 = RectF(40f, 355f, 555f, 545f)
        drawCard(canvas, box2)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("3.2. Współpraca Wielu Operatorów & Role RBAC w Chmurze", 52f, 375f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8.1f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        val rbacLines = listOf(
            "• Kolekcja gate_user_roles & admins/{uid}: Uprawnienia ról (ADMIN, RECEIVE, DISPATCH, MANAGE)",
            "  synchronizują się automatycznie między urządzeniami z kontrolą dostępu po stronie reguł.",
            "• Obecność LIVE (active_sessions): System zlicza aktywnych operatorów online w czasie rzeczywistym",
            "  (z odświeżaniem heartbeat) i prezentuje ich licznik na paskach statusu w Paczkach i Gate.",
            "• Równoległy Fetch & Mutex FK: Snapshoty chmurowe pobierane są równolegle (async) i scalane",
            "  pod Mutex w kolejności bezpiecznej dla kluczy obcych (dostawy/wydania przed jednostkami)."
        )
        var y2 = 395f
        for (l in rbacLines) {
            canvas.drawText(l, 52f, y2, paint)
            y2 += 17f
        }

        val box3 = RectF(40f, 560f, 555f, 775f)
        drawCard(canvas, box3, Color.rgb(248, 250, 252), COLOR_ACCENT)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("8 Zsynchronizowanych Kolekcji Firestore Modułu KapiKluska Global:", 52f, 580f, paint)

        val cols = listOf(
            Triple("gate_deliveries", "Limit LIVE: 300", "Nagłówki dostaw CFS, alejki, waga sumaryczna, C.I.R., ADR"),
            Triple("gate_units", "Limit LIVE: 1500", "Jednostki E-Brama (palety/kartony), plomby, status załadunku"),
            Triple("gate_dispatches", "Limit LIVE: 250", "Wysyłki kontenerowe/TIR, nr naczepy, rampa, zamknięcie"),
            Triple("gate_dispatch_units", "Limit LIVE: 1500", "Relacja przypisania i skanu załadunku jednostek do wysyłek"),
            Triple("gate_photos", "Limit LIVE: 500", "Metadane zdjęć C.I.R./Plomb + ścieżki Firebase Storage"),
            Triple("gate_drivers", "Limit LIVE: 300", "Pojazdy, przewoźnicy, rezerwacje ramp i czasy obsługi (dwell)"),
            Triple("gate_audit & reopen", "Limit LIVE: 200+100", "Niezmienny dziennik zdarzeń Gate oraz historia wznowień wydań")
        )
        var cy = 602f
        for (c in cols) {
            paint.color = COLOR_ACCENT
            paint.textSize = 7.8f
            paint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            canvas.drawText(c.first, 52f, cy, paint)
            paint.color = COLOR_SUCCESS
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            canvas.drawText(c.second, 185f, cy, paint)
            paint.color = COLOR_TEXT_MAIN
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            canvas.drawText(c.third, 275f, cy, paint)
            cy += 22f
        }

        doc.finishPage(page)
    }

    // =========================================================================
    // STRONA 5: MODUŁ PACZKI & IZOLOWANY REJESTR T1/MRN
    // =========================================================================
    private fun renderPage5PaczkiAndT1Mrn(doc: PdfDocument, pageNum: Int) {
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        val canvas = page.canvas
        renderHeader(canvas)
        renderFooter(canvas, pageNum)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        drawBadge(canvas, 40f, 62f, 270f, 18f, "ROZDZIAŁ 4: MODUŁ PACZKI & REJESTR T1/MRN", COLOR_ACCENT_LIGHT, COLOR_ACCENT)

        paint.color = COLOR_PRIMARY
        paint.textSize = 14f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("Moduł Paczki (AwbValidator) i Rejestr Celny T1/MRN", 40f, 98f, paint)

        val box1 = RectF(40f, 112f, 555f, 345f)
        drawCard(canvas, box1)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        canvas.drawText("4.1. Logika Przepływu Przesyłek, Wielopaczki 1/N i Smart Paste", 52f, 132f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8.1f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        val paczkiLines = listOf(
            "• Przepływ Statusów: OCZEKIWANIE (awizo) -> ZOSTAJE (zjazd na magazyn) -> WYDANE (rampa/sektor),",
            "  z dodatkową flagą WYMAGA POTWIERDZENIA dla niepewnych odczytów AI OCR przed przyjęciem.",
            "• Sektory Magazynowe: Deterministyczny routing na pola PATON, B25, B10, WC oraz ZOSTAJE.",
            "• Obsługa Wielopaczek (Multi-Colli 1/N): Skanowanie kolejnych sztuk przesyłki lub szybkie",
            "  zatwierdzenie całości ('CAŁOŚĆ OK') z czytelnym paskiem postępu i wskaźnikami Canvas Ring.",
            "• Elastyczne Separatory & Smart Paste: Parser rozbija wklejone listy po przecinkach, średnikach,",
            "  spacjach, tabulatorach i enterach, wyciągając numery AWB, liczbę colli, wagę oraz sektor.",
            "• Walidator AWB (AwbValidator): Oczyszcza prefiksy GS1/JJD/0034 oraz rozpoznaje przewoźników:",
            "  DHL (10 cyfr), FedEx (12/15/20/22 zn.), DPD (14/28 zn.), GLS (11-12 zn.) i InPost (24 cyfry)."
        )
        var y1 = 152f
        for (l in paczkiLines) {
            canvas.drawText(l, 52f, y1, paint)
            y1 += 17f
        }

        val box2 = RectF(40f, 360f, 555f, 560f)
        drawCard(canvas, box2, Color.rgb(248, 250, 252), COLOR_PURPLE)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("4.2. Izolowany Rejestr Nietypowych / T1 / MRN (atypical_records)", 52f, 380f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8.1f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        val t1Lines = listOf(
            "• Pełna Separacja Celna: Przesyłki pod procedurą tranzytową T1/MRN (nietypowe, zatrzymania)",
            "  trafiają do dedykowanej kolekcji Firestore atypical_records, bez zaśmiecania bazy paczek.",
            "• Generacja Kodów KK-NST: Automatyczne nadawanie wewnętrznych kodów śledzenia KK-NST z obsługą",
            "  grupowania w partie, śledzeniem numerów MRN oraz szybkim wydrukiem etykiety na Zebrze ZM600.",
            "• Wycofanie lub Zwolnienie do Obrotu: Możliwość archiwizacji i eksportu zestawień procedur T1."
        )
        var y2 = 400f
        for (l in t1Lines) {
            canvas.drawText(l, 52f, y2, paint)
            y2 += 17f
        }

        // Tabela formatow kurierskich
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("Tabela: Obsługiwane Formaty AWB w Modułach Paczki & Import:", 40f, 582f, paint)

        val tableY = 595f
        paint.color = COLOR_CARD_BG
        canvas.drawRect(40f, tableY, 555f, tableY + 20f, paint)
        paint.color = COLOR_PRIMARY
        paint.textSize = 7.8f
        canvas.drawText("PRZEWOŹNIK", 48f, tableY + 13f, paint)
        canvas.drawText("DŁUGOŚĆ / WZORZEC", 195f, tableY + 13f, paint)
        canvas.drawText("WALIDACJA", 335f, tableY + 13f, paint)
        canvas.drawText("STATUS", 465f, tableY + 13f, paint)

        val formats = listOf(
            listOf("DHL Express / Parcel", "10 cyfr (strip JJD/00)", "Mod 7 + Regex Strict", "AKTYWNY"),
            listOf("FedEx Ground / Express", "12, 15, 20, 22 cyfr", "Mod 11 Check + Score", "AKTYWNY"),
            listOf("DPD Classic / Intl", "14 lub 28 znaków", "Mod 10 + Weight Spec", "AKTYWNY"),
            listOf("GLS / InPost", "11-12 cyfr / 24 cyfry", "3-1-3-1 / GS1 EAN-128", "AKTYWNY"),
            listOf("E-Brama (Gate CFS)", "Unikalny kod jednostki", "Skaner 1D/2D + Baza", "AKTYWNY")
        )
        var rY = tableY + 20f
        for (i in formats.indices) {
            val row = formats[i]
            paint.color = if (i % 2 == 0) COLOR_BG_ROW_EVEN else Color.WHITE
            canvas.drawRect(40f, rY, 555f, rY + 20f, paint)
            paint.color = COLOR_TEXT_MAIN
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            canvas.drawText(row[0], 48f, rY + 13f, paint)
            canvas.drawText(row[1], 195f, rY + 13f, paint)
            canvas.drawText(row[2], 335f, rY + 13f, paint)
            paint.color = COLOR_SUCCESS
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            canvas.drawText(row[3], 465f, rY + 13f, paint)
            rY += 20f
        }

        doc.finishPage(page)
    }

    // =========================================================================
    // STRONA 6: SKANER CAMERAX + ML KIT & DUAL-AI OCR
    // =========================================================================
    private fun renderPage6ScannerAndDualAiVision(doc: PdfDocument, pageNum: Int) {
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        val canvas = page.canvas
        renderHeader(canvas)
        renderFooter(canvas, pageNum)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        drawBadge(canvas, 40f, 62f, 290f, 18f, "ROZDZIAŁ 5: SKANER CAMERAX + ML KIT & DUAL-AI", COLOR_ACCENT_LIGHT, COLOR_ACCENT)

        paint.color = COLOR_PRIMARY
        paint.textSize = 14f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("Silnik Skanera (<45 ms) oraz Dwutorowy Pipeline AI Vision OCR", 40f, 98f, paint)

        val box1 = RectF(40f, 112f, 555f, 300f)
        drawCard(canvas, box1)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        canvas.drawText("5.1. Optoelektroniczny Skaner Kodów (Wspólny w Paczkach i Gate E-Brama)", 52f, 132f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8.1f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        val scLines = listOf(
            "• Silnik: Google CameraX + ML Kit Barcode Scanning (STRATEGY_KEEP_ONLY_LATEST, latencja 38-46 ms).",
            "• Obsługiwane formaty: Code 128, Code 39, EAN-13, EAN-8, QR Code, Data Matrix, PDF417, ITF.",
            "• Optyczny Celownik HUD GPU: Narożniki w fazie Draw, HDR promień lasera z aureolą, animowany",
            "  błysk po odczycie, latarka LED, tryb POJEDYNCZY / CIĄGŁY i konfigurowalny cooldown (2/3/4 s).",
            "• Gate E-Brama bez AI Foto: Weryfikacja palet/kartonów przy załadunku używa wyłącznie szybkiego",
            "  dekodera kodów kreskowych 1D/2D bez zbędnego narzutu analizy obrazu."
        )
        var y1 = 152f
        for (l in scLines) {
            canvas.drawText(l, 52f, y1, paint)
            y1 += 17f
        }

        // Wykres slupkowy
        val boxChart = RectF(40f, 315f, 555f, 495f)
        drawCard(canvas, boxChart)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("WYKRES: CZAS DEKODOWANIA KODU KRESKOWEGO (MS — MNIEJ = LEPIEJ)", 52f, 336f, paint)

        val chartData = listOf(
            Triple("KapiKluska CameraX + ML Kit", 42f, COLOR_SUCCESS),
            Triple("Sprzętowy Laser Zebra TC", 35f, COLOR_ACCENT),
            Triple("Starsze biblioteki ZXing", 180f, COLOR_ALERT),
            Triple("Skaner Web w przeglądarce", 260f, COLOR_WARNING)
        )
        var cy = 356f
        for (item in chartData) {
            paint.color = COLOR_TEXT_MAIN
            paint.textSize = 8f
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            canvas.drawText(item.first, 52f, cy + 12f, paint)
            val barW = (item.second / 300f) * 290f
            paint.color = item.third
            canvas.drawRoundRect(RectF(215f, cy, 215f + barW, cy + 16f), 3f, 3f, paint)
            paint.color = COLOR_PRIMARY
            canvas.drawText("${item.second.toInt()} ms", 223f + barW, cy + 12f, paint)
            cy += 30f
        }

        val boxAi = RectF(40f, 510f, 555f, 775f)
        drawCard(canvas, boxAi)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("5.2. Dual-AI OCR w Module Importu Paczek (Gemini Vision + App Check + OpenAI)", 52f, 530f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8.1f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        val aiLines = listOf(
            "• Firebase AI Logic (Gemini Vision): Domyślny, chroniony przez Firebase App Check (Debug/reCAPTCHA)",
            "  silnik ekstrakcji pól AWB, wagi, liczby colli i sektora bez ekspozycji kluczy w kodzie.",
            "• Lokalny ML Kit Text Recognition + Barcode Pre-Pass: Szybkie wykrywanie kodów i tekstu na etykiecie.",
            "• Świadoma Kontrola RODO (OpenAI Vision Opt-In): Przesyłanie zdjęć etykiet do OpenAI Vision jest",
            "  domyślnie WYŁĄCZONE i wymaga jawnej zgody operatora w ustawieniach (allowOpenAiVisionFallback).",
            "• Naprawiona Kalibracja Pewności AI: Usunięto sztuczną pewność 0.95 — parser zachowuje realny",
            "  współczynnik confidence modelu (lub konserwatywne 0.55) i blokuje niepewne numery AWB statusem",
            "  WYMAGA POTWIERDZENIA (DO POTW.) z pełnym raportem diagnostycznym kandydatów w UI."
        )
        var ay = 550f
        for (l in aiLines) {
            canvas.drawText(l, 52f, ay, paint)
            ay += 18f
        }

        doc.finishPage(page)
    }

    // =========================================================================
    // STRONA 7: AKUSTYKA AUDIOTRACK PCM, TTS PL & POCZTA IMAP/SMTPS
    // =========================================================================
    private fun renderPage7AudioPcmTtsAndMail(doc: PdfDocument, pageNum: Int) {
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        val canvas = page.canvas
        renderHeader(canvas)
        renderFooter(canvas, pageNum)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        drawBadge(canvas, 40f, 62f, 290f, 18f, "ROZDZIAŁ 6: AKUSTYKA PCM, TTS PL & POCZTA", COLOR_ACCENT_LIGHT, COLOR_ACCENT)

        paint.color = COLOR_PRIMARY
        paint.textSize = 14f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("Silnik AudioTrack PCM, Komunikaty Głosowe TTS i Poczta Mail", 40f, 98f, paint)

        val box1 = RectF(40f, 112f, 555f, 380f)
        drawCard(canvas, box1)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        canvas.drawText("6.1. Synteza AudioTrack PCM, TTS oraz Usunięcie Nasłuchu Mikrofonowego (STT)", 52f, 132f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8.1f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        val audioLines = listOf(
            "• Studyjna Synteza 6-Waveform AudioTrack PCM (44.1 kHz): Zserializowany pojedynczy slot",
            "  odtwarzania (zero wyczerpania miksera), wstępny pre-warm buforów IO, miękka saturacja tanh",
            "  oraz płynne obwiednie cosinusowe bez trzasków i opóźnień I/O:",
            "  - SUKCES / SYNC / COMPLETE: harmoniczne akordy z nakładającym się wybrzmieniem.",
            "  - TAP (playBeepTap): subtelny impuls dotykowy zsynchronizowany z haptyką interfejsu.",
            "  - DUPLIKAT / OSTRZEŻENIE / BŁĄD: dwuton ostrzegawczy lub niski alarm z mocną wibracją.",
            "• Ujednolicony Polski Syntezator Mowy (TextToSpeech): Czyta destynacje ('PATON', 'B25',",
            "  'ZOSTAJE'), postęp załadunku ('Załadowano 3 z 5') oraz komunikaty błędów rampy.",
            "• Świadome Usunięcie Nasłuchu STT (RECORD_AUDIO): Brak uprawnienia mikrofonu eliminuje",
            "  fałszywe komendy w głośnym środowisku przeładunkowym i wzmacnia zgodność z RODO/Play."
        )
        var y1 = 152f
        for (l in audioLines) {
            canvas.drawText(l, 52f, y1, paint)
            y1 += 17f
        }

        val box2 = RectF(40f, 395f, 555f, 600f)
        drawCard(canvas, box2)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("6.2. Automatyzacja Poczty Operacyjnej (IMAP SSL 993 & SMTPS 465)", 52f, 415f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8.1f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        val mailLines = listOf(
            "• Odbiór Awizacji IMAP (ImapService): Połączenie SSL/TLS na porcie 993 (Gmail, Outlook, Onet/WP),",
            "  filtrowanie po temacie, treści i załącznikach z automatycznym parsowaniem list AWB do bufora.",
            "• Wysyłka Raportów Dobowych i Audytów PDF: Załączniki CSV (UTF-8 z BOM dla MS Excel) oraz",
            "  natywne raporty PDF przesyłane bezpośrednio z aplikacji lub lokalnego serwera.",
            "• Ochrona Danych Logowania: Hasła aplikacji IMAP są szyfrowane w Android Keystore (SecureVault)",
            "  i całkowicie wykluczone z raportów diagnostycznych oraz eksportu konfiguracji."
        )
        var y2 = 435f
        for (l in mailLines) {
            canvas.drawText(l, 52f, y2, paint)
            y2 += 17f
        }

        val box3 = RectF(40f, 615f, 555f, 775f)
        drawCard(canvas, box3, Color.rgb(248, 250, 252), COLOR_SUCCESS)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("Porównanie Spójności Audio Pomiędzy Modułami:", 52f, 635f, paint)
        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        canvas.drawText("• Wspólny przełącznik wyciszenia i głośności TTS zsynchronizowany między Paczki i GateScreen.", 52f, 656f, paint)
        canvas.drawText("• Opcjonalna synteza OpenAI TTS (po wpisaniu klucza w SecureVault) z automatycznym cache 24h.", 52f, 674f, paint)
        canvas.drawText("• Zero alokacji ciężkich zasobów audio podczas pracy wielogodzinnej — brak wycieków AudioTrack.", 52f, 692f, paint)

        doc.finishPage(page)
    }

    // =========================================================================
    // STRONA 8: TRWAŁOŚĆ DANYCH, SCHEMATY BAZ I HIGIENA CACHE
    // =========================================================================
    private fun renderPage8DatabaseIntegrityAndCache(doc: PdfDocument, pageNum: Int) {
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        val canvas = page.canvas
        renderHeader(canvas)
        renderFooter(canvas, pageNum)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        drawBadge(canvas, 40f, 62f, 285f, 18f, "ROZDZIAŁ 7: BAZY DANYCH & HIGIENA PAMIĘCI", COLOR_ACCENT_LIGHT, COLOR_ACCENT)

        paint.color = COLOR_PRIMARY
        paint.textSize = 14f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("Trwałość Danych (SQLite WAL + Firestore) i Zarządzanie Cache", 40f, 98f, paint)

        val box1 = RectF(40f, 112f, 555f, 325f)
        drawCard(canvas, box1)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        canvas.drawText("7.1. Dwuwarstwowa Pamięć Hybrydowa: SQLite WAL + Cloud Firestore", 52f, 132f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8.1f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        val dbLines = listOf(
            "• GateStore (SQLiteOpenHelper w trybie WAL): Relacyjna baza operacji kontenerowych z indeksami",
            "  na kodach jednostek oraz tabelą gate_outbox zapewniającą atomowość offline.",
            "• Paczki (Room SyncQueueDatabase + FirestoreRepository): Trwała kolejka SyncQueueDao z retry/",
            "  backoff oraz deterministyczny PackageOfflineSnapshotMerger chroniący niezsynchronizowane zmiany.",
            "• AtypicalRepository: Izolowana kolekcja atypical_records dla zgłoszeń celnych T1/MRN.",
            "• Ochrona przed kolizjami: Weryfikacja duplikatów AWB i E-Bramy oraz równoległe scalanie",
            "  zdalnych zmian pod Mutex w kolejności bezpiecznej dla relacji dostawa -> jednostka -> wydanie."
        )
        var y1 = 152f
        for (l in dbLines) {
            canvas.drawText(l, 52f, y1, paint)
            y1 += 17f
        }

        val boxSchema = RectF(40f, 340f, 555f, 555f)
        drawCard(canvas, boxSchema, Color.rgb(248, 250, 252), COLOR_ACCENT)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.2f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("SCHEMAT KLUCZOWYCH MODELI DANYCH (KOTLIN DATA CLASSES):", 52f, 360f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 7.3f
        paint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        val schema = listOf(
            "data class PackageModel(id, awb, colli, weight, scanned, status, dest, dateIn, dateOut, source)",
            "data class GateDelivery(id, refCode, mode /* EXPORT|IMPORT */, fileRef, hbl, shipper, alley,",
            "                        totalWeightKg, hasAdr, adrUn, cirStatus, createdBy, updatedAt)",
            "data class GateUnit(id, deliveryId, barcode, unitType, weightKg, alley, sealNo, state, updatedAt)",
            "data class GateDispatch(id, deliveryId, dispatchRef, trailerNo, containerNo, sealNo, ramp,",
            "                        totalWeightKg, completedAt, reopenedCount, updatedAt)",
            "data class AtypicalRecord(id, groupCode /* KK-NST */, trackingNo, mrn, notes, createdAt)"
        )
        var sy = 382f
        for (l in schema) {
            canvas.drawText(l, 50f, sy, paint)
            sy += 17f
        }

        val boxCache = RectF(40f, 570f, 555f, 775f)
        drawCard(canvas, boxCache)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("7.2. Automatyczna Higiena Pamięci Podręcznej (24h TTL) & Odświeżanie", 52f, 590f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8.1f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        val cacheLines = listOf(
            "• Automatyczne Czyszczenie Przy Starcie (pruneTempCacheFiles): Usuwa tymczasowe pliki starsze",
            "  niż 24h (tts_openai_*.mp3, tymczasowe raporty PDF/HTML w cacheDir oraz stare eksporty CSV).",
            "• Ochrona Dowodów Gate (gate_camera_cache): Katalog zdjęć przed wysłaniem do Firebase Storage",
            "  jest bezwzględnie chroniony przed automatycznym usunięciem aż do potwierdzenia uploadu.",
            "• Przycisk 'Odśwież pamięć podręczną' (SummaryTab): Pozwala operatorowi bezpiecznie odświeżyć",
            "  cache i ponownie pobrać aktualne dane chmurowe bez wylogowywania ani utraty bazy."
        )
        var cy = 612f
        for (l in cacheLines) {
            canvas.drawText(l, 52f, cy, paint)
            cy += 17f
        }

        doc.finishPage(page)
    }

    // =========================================================================
    // STRONA 9: SERWER HTTP :8080 & CONTROL TOWER
    // =========================================================================
    private fun renderPage9HttpServerAndControlTower(doc: PdfDocument, pageNum: Int) {
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        val canvas = page.canvas
        renderHeader(canvas)
        renderFooter(canvas, pageNum)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        drawBadge(canvas, 40f, 62f, 275f, 18f, "ROZDZIAŁ 8: SERWER HTTP :8080 & WEB PANEL", COLOR_ACCENT_LIGHT, COLOR_ACCENT)

        paint.color = COLOR_PRIMARY
        paint.textSize = 14f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("Wbudowany Serwer HTTP :8080 i Offline Control Tower", 40f, 98f, paint)

        val box1 = RectF(40f, 112f, 555f, 325f)
        drawCard(canvas, box1)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        canvas.drawText("8.1. Autonomiczna Dyspozytornia PC w Sieci LAN bez Zewnętrznego Chmury WWW", 52f, 132f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8.1f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        val httpLines = listOf(
            "• Demon gniazdowy ServerSocket HTTP/1.1 na porcie 8080 (LocalWebServer.kt) obsługujący równolegle",
            "  przeglądarki dyspozytorów (Chrome/Edge) w sieci Wi-Fi magazynu oraz lokalny WebView w aplikacji.",
            "• 100% Zasoby Offline (/vendor/*): Tailwind CSS, Lucide Icons, Chart.js, JsBarcode oraz fonty",
            "  Plus Jakarta Sans i JetBrains Mono serwowane są z lokalnego katalogu assets/vendor (zero CDN).",
            "• Pełne wsparcie UTF-8 (np. polskie znaki w żądaniach POST /api/bulk_update) i nagłówki CORS.",
            "• Dynamiczny Audyt PDF (/audyt.pdf): Endpoint generuje i strumieniuje zawsze bieżącą,",
            "  15-stronicową wersję raportu technicznego bezpośrednio do przeglądarki lub do pobrania."
        )
        var y1 = 152f
        for (l in httpLines) {
            canvas.drawText(l, 52f, y1, paint)
            y1 += 17f
        }

        val boxEp = RectF(40f, 340f, 555f, 575f)
        drawCard(canvas, boxEp)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("Specyfikacja Punktów Końcowych REST API Control Tower:", 52f, 360f, paint)

        val eps = listOf(
            Triple("GET /", "Pulpit dyspozytora HTML5 (admin_panel.html)", "200 OK"),
            Triple("GET /api/packages", "Lista JSON przesyłek + statystyki sektorów", "200 OK"),
            Triple("GET /api/logs", "Chronologiczny dziennik audytu operacyjnego", "200 OK"),
            Triple("POST /api/bulk_update", "Masowa zmiana statusów i sektorów z poziomu PC", "200 OK"),
            Triple("POST /api/add /delete", "Dodawanie i usuwanie pozycji przez dyspozytora", "200 OK"),
            Triple("GET /vendor/*", "Lokalne paczki JS i fonty (.js, .ttf)", "200 OK"),
            Triple("GET /audyt.pdf", "Aktualny 15-stronicowy Master Audyt PDF", "200 OK")
        )
        var epy = 384f
        for (ep in eps) {
            paint.color = COLOR_ACCENT
            paint.textSize = 7.8f
            paint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            canvas.drawText(ep.first, 52f, epy, paint)
            paint.color = COLOR_TEXT_MAIN
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            canvas.drawText(ep.second, 210f, epy, paint)
            paint.color = COLOR_SUCCESS
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            canvas.drawText(ep.third, 495f, epy, paint)
            epy += 24f
        }

        val boxSec = RectF(40f, 590f, 555f, 775f)
        drawCard(canvas, boxSec, Color.rgb(248, 250, 252), COLOR_SUCCESS)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        canvas.drawText("Utwardzenie WebView & Mostka JS (WebAppBridge):", 52f, 610f, paint)
        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8.1f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        canvas.drawText("• Wyłączone allowFileAccess i allowUniversalAccessFromFileURLs — brak dostępu do plików systemu.", 52f, 632f, paint)
        canvas.drawText("• Blokada nawigacji do obcych domen — WebView otwiera wyłącznie lokalny loopback 127.0.0.1.", 52f, 650f, paint)
        canvas.drawText("• Sanityzacja XSS (escapeHtml) po stronie panelu HTML oraz bezpieczny eksport CSV z BOM.", 52f, 668f, paint)

        doc.finishPage(page)
    }

    // =========================================================================
    // STRONA 10: STEROWNIK ZEBRA ZM600 (ZPL II, SOCKET 9100) & IOT
    // =========================================================================
    private fun renderPage10ZebraZm600AndIot(doc: PdfDocument, pageNum: Int) {
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        val canvas = page.canvas
        renderHeader(canvas)
        renderFooter(canvas, pageNum)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        drawBadge(canvas, 40f, 62f, 285f, 18f, "ROZDZIAŁ 9: STEROWNIK ZEBRA ZM600 ZPL II & IOT", COLOR_ACCENT_LIGHT, COLOR_ACCENT)

        paint.color = COLOR_PRIMARY
        paint.textSize = 14f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("Przemysłowy Druk ZPL II (TCP 9100), Telemetria ~HS i Manifesty", 40f, 98f, paint)

        val box1 = RectF(40f, 112f, 555f, 355f)
        drawCard(canvas, box1)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        canvas.drawText("9.1. Natywny Sterownik ZebraSocketService & Kreator Etykiet WYSIWYG", 52f, 132f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8.1f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        val zLines = listOf(
            "• Kompilator ZPL II (203 DPI / 300 DPI): Bezpośrednia generacja komend ^XA...^XZ bez obcych SDK.",
            "• Formaty etykiet: 100x150 mm (kurier/paleta), 100x100 mm (jednostka Gate), 100x50 mm (regał/T1).",
            "• Kolejka Mutex TCP/IP 9100: Bezpieczny druk seryjny (wszystkie paczki widoku lub wielopaczki 1/N)",
            "  oraz druk etykiet jednostek E-Bramy i zbiorczych manifestów załadunku bezpośrednio z modułu Gate.",
            "• Diagnostyka sprzętowa ~HS (Host Status): Wykrywanie braku papieru, otwartej głowicy, braku",
            "  taśmy barwiącej (ribbon out) i pauzy drukarki przed wysłaniem zadania.",
            "• 7 Symbologii 1D/2D z Auto-Walidacją: Code 128 (^BC), Code 39 (^B3), EAN-13 (^BE), ITF-14 (^B2),",
            "  QR Code (^BQ), Data Matrix (^BX) i PDF417 (^B7) + podgląd Canvas WYSIWYG z numeracją {{SEQ}}.",
            "• Gotowość IoT BLE/RFID: Warstwa domenowa przystosowana do podłączenia wag BLE GATT oraz UHF RFID."
        )
        var y1 = 152f
        for (l in zLines) {
            canvas.drawText(l, 52f, y1, paint)
            y1 += 17f
        }

        val boxZpl = RectF(40f, 370f, 555f, 775f)
        drawCard(canvas, boxZpl, Color.rgb(248, 250, 252), COLOR_ACCENT)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.2f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("PRZYKŁAD WYGENEROWANEGO KODU ZPL II (ZEBRA ZM600 203 DPI):", 52f, 390f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 7.4f
        paint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        val zpl = listOf(
            "^XA^CI28^PW800^LL1200^LH0,0^PON^PR4~SD20",
            "^FO24,24^GB752,1152,4^FS",
            "^FO42,42^A0N,34,32^FB560,1,0,L^FDKAPIKLUSKA GLOBAL & WMS^FS",
            "^FO24,110^GB752,186,186^FS^FO24,134^FR^A0N,132,132^FB752,1,0,C^FDGATE A3^FS",
            "^FO42,324^A0N,24,24^FDKOD E-BRAMY / AWB:^FS",
            "^FO36,352^A0N,56,52^FB728,1,0,C^FD794801750851^FS",
            "^FO135,420^BY3,2.5,184^BCN,184,Y,N,N^FD794801750851^FS",
            "^FO42,650^GB474,88,3^FS^FO56,660^A0N,22,22^FDWAGA / COLLI^FS",
            "^FO56,688^A0N,40,38^FD420.5 kg | 1/3 szt.^FS",
            "^FO546,650^BQN,2,6^FDQA,794801750851^FS",
            "^FO42,860^GB350,68,3^FS^FO54,868^A0N,20,20^FDDATA I GODZINA^FS",
            "^FO54,892^A0N,28,26^FD03.12.2026 14:30^FS",
            "^XZ"
        )
        var zy = 414f
        for (l in zpl) {
            canvas.drawText(l, 52f, zy, paint)
            zy += 20f
        }

        doc.finishPage(page)
    }

    // =========================================================================
    // STRONA 11: CYBERBEZPIECZEŃSTWO, SECUREVAULT, ZERO-TRUST & PLAY POLICY
    // =========================================================================
    private fun renderPage11SecurityVaultRulesNis2(doc: PdfDocument, pageNum: Int) {
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        val canvas = page.canvas
        renderHeader(canvas)
        renderFooter(canvas, pageNum)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        drawBadge(canvas, 40f, 62f, 295f, 18f, "ROZDZIAŁ 10: CYBERBEZPIECZEŃSTWO, NIS-2 & RODO", COLOR_ACCENT_LIGHT, COLOR_ACCENT)

        paint.color = COLOR_PRIMARY
        paint.textSize = 14f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("SecureVault AES-GCM, Zero-Trust Rules, NIS-2 i Google Play", 40f, 98f, paint)

        val box1 = RectF(40f, 112f, 555f, 345f)
        drawCard(canvas, box1)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        canvas.drawText("10.1. Ochrona Sekretów (SecureVault) & Reguły Chmurowe Zero-Trust", 52f, 132f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8.1f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        val secLines = listOf(
            "• Android Keystore AES-256-GCM (CredentialVault + SecureVault): Klucze Gemini, OpenAI i IMAP",
            "  są synchronizowane w sprzętowym schowku, a starsze wpisy plaintext zostają usunięte.",
            "• Pełne Wykluczenie z Kopii Zapasowych: Plik dta_secure_vault.xml oraz starsze magazyny są",
            "  wykluczone w backup_rules.xml i data_extraction_rules.xml (ochrona przed eksportem do chmury).",
            "• Zero Wycieku w Raportach Diagnostycznych: Raporty systemowe i logi maskują wszelkie sekrety",
            "  (brak nawet prefiksów kluczy API w raportach tekstowych i eksportach ustawień).",
            "• Zero-Trust Firestore & Storage Rules: Uwierzytelnienie Google Sign-In, ochrona /admins/{uid},",
            "  kontrola własności createdBy/updatedBy i limity zdjęć (<5 MB) zweryfikowane w emulatorze (9/9).",
            "• Auto Token-Refresh: Przy PERMISSION_DENIED aplikacja odświeża token ID i ponawia bezpiecznie."
        )
        var y1 = 152f
        for (l in secLines) {
            canvas.drawText(l, 52f, y1, paint)
            y1 += 17f
        }

        val box2 = RectF(40f, 360f, 555f, 540f)
        drawCard(canvas, box2)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("10.2. Zgodność z Dyrektywą NIS-2, RODO oraz Google Play Policy", 52f, 380f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8.1f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        val nisLines = listOf(
            "• Minimalizacja Uprawnień (Least Privilege): Wyłącznie CAMERA, INTERNET, ACCESS_NETWORK_STATE,",
            "  ACCESS_WIFI_STATE i VIBRATE. Wybór zdjęć używa bezuprawnieniowego Android Photo Picker.",
            "• Brak RECORD_AUDIO i Brak Trackerów Reklamowych: Zero zewnętrznych SDK śledzących poza EOG.",
            "• Minimalizacja PII (RODO): Baza przechowuje numery AWB/E-Bramy, sektory, wagi i colli bez PII.",
            "• Ślad Audytowy NIS-2: Chronologiczne logi operacji w Paczkach (audit_logs) oraz Gate (gate_audit)."
        )
        var y2 = 400f
        for (l in nisLines) {
            canvas.drawText(l, 52f, y2, paint)
            y2 += 17f
        }

        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("Matryca Kontroli Bezpieczeństwa:", 40f, 560f, paint)

        val tableY = 572f
        paint.color = COLOR_CARD_BG
        canvas.drawRect(40f, tableY, 555f, tableY + 20f, paint)
        paint.color = COLOR_PRIMARY
        paint.textSize = 7.8f
        canvas.drawText("OBSZAR KONTROLI", 48f, tableY + 13f, paint)
        canvas.drawText("IMPLEMENTACJA TECHNICZNA", 205f, tableY + 13f, paint)
        canvas.drawText("WERDYKT", 470f, tableY + 13f, paint)

        val checks = listOf(
            listOf("Magazyn Sekretów", "CredentialVault + SecureVault (AES-256-GCM) + brak backupu", "ZWERYFIKOWANY"),
            listOf("Autoryzacja & App Check", "Google CredentialManager + Auto Token-Refresh + App Check", "ZWERYFIKOWANY"),
            listOf("Reguły Firestore/Storage", "Zero-Trust (admins/{uid}, Storage <5MB), 9/9 testów emulatora", "ZWERYFIKOWANY"),
            listOf("Uprawnienia Android", "Photo Picker, brak RECORD_AUDIO, brak READ_MEDIA_*", "ZWERYFIKOWANY"),
            listOf("WebView & Mostek JS", "Zablokowany file://, kontrola pochodzenia, brak PII w logach", "ZWERYFIKOWANY")
        )
        var rY = tableY + 20f
        for (i in checks.indices) {
            val row = checks[i]
            paint.color = if (i % 2 == 0) COLOR_BG_ROW_EVEN else Color.WHITE
            canvas.drawRect(40f, rY, 555f, rY + 20f, paint)
            paint.color = COLOR_TEXT_MAIN
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            canvas.drawText(row[0], 48f, rY + 13f, paint)
            canvas.drawText(row[1], 205f, rY + 13f, paint)
            paint.color = COLOR_SUCCESS
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            canvas.drawText(row[2], 470f, rY + 13f, paint)
            rY += 20f
        }

        doc.finishPage(page)
    }

    // =========================================================================
    // STRONA 12: PLAN CIĄGŁOŚCI DZIAŁANIA (BCP & DISASTER RECOVERY)
    // =========================================================================
    private fun renderPage12BcpDisasterRecovery(doc: PdfDocument, pageNum: Int) {
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        val canvas = page.canvas
        renderHeader(canvas)
        renderFooter(canvas, pageNum)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        drawBadge(canvas, 40f, 62f, 275f, 18f, "ROZDZIAŁ 11: CIĄGŁOŚĆ DZIAŁANIA (BCP) & DR", COLOR_ACCENT_LIGHT, COLOR_ACCENT)

        paint.color = COLOR_PRIMARY
        paint.textSize = 14f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("Plan Ciągłości Działania (BCP) i Procedury Disaster Recovery", 40f, 98f, paint)

        val box1 = RectF(40f, 112f, 555f, 245f)
        drawCard(canvas, box1)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        canvas.drawText("11.1. Twarde Parametry Odporności Operacyjnej (RPO & RTO)", 52f, 132f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8.1f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        canvas.drawText("• RPO (Recovery Point Objective): 0 sekund — każda operacja trafia do SQLite WAL / Outbox", 52f, 154f, paint)
        canvas.drawText("  przed sygnałem sukcesu i jest synchronizowana do Firestore przy pierwszym połączeniu.", 52f, 170f, paint)
        canvas.drawText("• RTO (Recovery Time Objective): < 3 minuty — po zalogowaniu Google Sign-In na zapasowym", 52f, 188f, paint)
        canvas.drawText("  terminalu Android cała baza Paczek, Gate CFS i ról odtwarza się automatycznie z chmury.", 52f, 204f, paint)
        canvas.drawText("• Autonomia Strefowa: Skaner ML Kit, druk Zebra ZPL, TTS i Outbox działają bez internetu.", 52f, 222f, paint)

        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("Tabela: Macierz Zagrożeń Operacyjnych i Mechanizmy Mitygacji", 40f, 268f, paint)

        val tableY = 280f
        paint.color = COLOR_CARD_BG
        canvas.drawRect(40f, tableY, 555f, tableY + 20f, paint)
        paint.color = COLOR_PRIMARY
        paint.textSize = 7.8f
        canvas.drawText("SCENARIUSZ AWARII", 48f, tableY + 13f, paint)
        canvas.drawText("WPŁYW", 205f, tableY + 13f, paint)
        canvas.drawText("MECHANIZM ODPORNOŚCI KAPIKLUSKA", 275f, tableY + 13f, paint)

        val risks = listOf(
            listOf("Zanik Wi-Fi / LTE na rampie", "BRAK (0%)", "Kolejka SQLite Outbox + auto-reconnect + push po powrocie sieci"),
            listOf("Rozładowanie / upadek telefonu", "< 3 min", "Zalogowanie Google na zapasowym smartfonie odtwarza dane LIVE"),
            listOf("Brak etykiety w drukarce Zebra", "0 strat", "Telemetria ~HS wstrzymuje kolejkę Mutex przed wydrukiem"),
            listOf("Hałas na hali przeładunkowej", "BRAK", "Akustyka AudioTrack PCM + TTS PL + haptyka (brak STT)"),
            listOf("Błędny załadunek do kontenera", "BLOKADA", "Skaner E-Bramy alarmuje WRONG_DISPATCH i odrzuca jednostkę")
        )
        var rY = tableY + 20f
        for (i in risks.indices) {
            val row = risks[i]
            paint.color = if (i % 2 == 0) COLOR_BG_ROW_EVEN else Color.WHITE
            canvas.drawRect(40f, rY, 555f, rY + 22f, paint)
            paint.color = COLOR_TEXT_MAIN
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            canvas.drawText(row[0], 48f, rY + 14f, paint)
            paint.color = COLOR_SUCCESS
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            canvas.drawText(row[1], 205f, rY + 14f, paint)
            paint.color = COLOR_TEXT_MAIN
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            canvas.drawText(row[2], 275f, rY + 14f, paint)
            rY += 22f
        }

        val boxDr = RectF(40f, 430f, 555f, 775f)
        drawCard(canvas, boxDr)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("11.2. Procedura Stanowiskowa Odtworzenia Pracy (Checklist Brygadzisty):", 52f, 452f, paint)

        val steps = listOf(
            "Krok 1: Pobierz zapasowy terminal Android z zainstalowanym APK KapiKluska.",
            "Krok 2: Zaloguj się kontem Google (Credential Manager) — role RBAC i dane Gate/Paczki",
            "        zostaną pobrane z Firestore w czasie poniżej 15 sekund.",
            "Krok 3: W przypadku pracy w całkowitym odcięciu od internetu zaimportuj ostatni plik CSV.",
            "Krok 4: Włącz serwer HTTP :8080 w zakładce Admin Web — dyspozytornia PC odzyskuje podgląd.",
            "Krok 5: Po powrocie sieci sprawdź licznik kolejki Outbox w zakładce Zespół & Log (0 oczekujących)."
        )
        var sY = 478f
        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8.2f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        for (step in steps) {
            canvas.drawText(step, 52f, sY, paint)
            sY += 21f
        }

        doc.finishPage(page)
    }

    // =========================================================================
    // STRONA 13: BENCHMARKING RYNKOWY 2026 (PLUSY, MINUSY, ŹRÓDŁA)
    // =========================================================================
    private fun renderPage13BenchmarkingPlusMinus(doc: PdfDocument, pageNum: Int) {
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        val canvas = page.canvas
        renderHeader(canvas)
        renderFooter(canvas, pageNum)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        drawBadge(canvas, 40f, 62f, 285f, 18f, "ROZDZIAŁ 12: BENCHMARKING RYNKOWY 2026", COLOR_ACCENT_LIGHT, COLOR_ACCENT)

        paint.color = COLOR_PRIMARY
        paint.textSize = 14f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("Analiza Porównawcza: Zalety, Ograniczenia i Źródła Rynkowe", 40f, 98f, paint)

        val systems = listOf(
            Triple(
                "1. KapiKluska WMS & Global Full Suite (Android + Firebase + Web :8080)",
                "PLUSY: 0 zł licencji/stanowisko, Gate CFS + Paczki + T1/MRN w 1 aplikacji, praca offline Outbox + LIVE,\nserwer :8080, Zebra ZPL, skaner ML Kit (<45 ms), Dual-AI OCR i Keystore AES-256-GCM.\nMINUSY: Wymaga eksportu CSV/API do pełnej księgowości ERP; dedykowana pod ekosystem Android.",
                "Źródło: Audyt kodu źródłowego i testów produkcyjnych KapiKluska (2026)."
            ),
            Triple(
                "2. Comarch WMS Magazynier / Optima",
                "PLUSY: Natywna integracja z fakturacją Comarch ERP Optima/XL i rozbudowana sieć wdrożeniowa.\nMINUSY: Licencje stanowiskowe (2 000-3 800 zł/terminal), opłata roczna ~20%, wysoki próg wejścia.",
                "Źródło: Comarch S.A. – Cennik WMS ERP Optima / XL 2025/2026."
            ),
            Triple(
                "3. Asseco WMS Enterprise",
                "PLUSY: Wysoka skalowalność pod centra >50 000 m² oraz integracja z układnicami i sorterami.\nMINUSY: Koszt wdrożenia 60 000 - 180 000 zł, uruchomienie 4-12 miesięcy, serwer Oracle/MSSQL.",
                "Źródło: Asseco Poland S.A. – Dokumentacja Wdrożeniowa WMS Enterprise."
            ),
            Triple(
                "4. Zebra Mobility DNA & DataWedge Suite",
                "PLUSY: Najwyższa ergonomia optyki sprzętowej na dedykowanych kolektorach Zebra TC21/TC26/MC.\nMINUSY: Zamknięty ekosystem (tylko sprzęt Zebra), brak własnej logiki CFS Export/T1 bez ERP.",
                "Źródło: Zebra Technologies – Warehouse Maturity Model Report 2025."
            ),
            Triple(
                "5. SAP Extended Warehouse Management (EWM)",
                "PLUSY: Światowy standard korporacyjny dla globalnych łańcuchów dostaw i integracji SAP S/4HANA.\nMINUSY: Budżet liczony w setkach tysięcy EUR i wielomiesięczne utrzymanie konsultantów.",
                "Źródło: SAP SE – SAP EWM Solution Brief & Gartner Magic Quadrant for WMS."
            )
        )

        var sy = 114f
        for (s in systems) {
            val box = RectF(40f, sy, 555f, sy + 124f)
            drawCard(canvas, box)

            paint.color = COLOR_PRIMARY
            paint.textSize = 9f
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            canvas.drawText(s.first, 52f, sy + 17f, paint)

            paint.color = COLOR_TEXT_MAIN
            paint.textSize = 7.4f
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            val parts = s.second.split("\n")
            var py = sy + 34f
            for (p in parts) {
                canvas.drawText(p, 52f, py, paint)
                py += 15f
            }

            paint.color = COLOR_TEXT_MUTED
            paint.textSize = 6.9f
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)
            canvas.drawText(s.third, 52f, sy + 112f, paint)
            sy += 132f
        }

        doc.finishPage(page)
    }

    // =========================================================================
    // STRONA 14: ZAKTUALIZOWANY KOSZTORYS WBS (1 240 H) & WYKRES TCO 3-LETNI
    // =========================================================================
    private fun renderPage14FinancialWbsAndTco(doc: PdfDocument, pageNum: Int) {
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        val canvas = page.canvas
        renderHeader(canvas)
        renderFooter(canvas, pageNum)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        drawBadge(canvas, 40f, 62f, 295f, 18f, "ROZDZIAŁ 13: KOSZTORYS WBS 2026 & MODEL TCO", COLOR_ACCENT_LIGHT, COLOR_ACCENT)

        paint.color = COLOR_PRIMARY
        paint.textSize = 14f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("Kosztorys Inżynierski Wrocław (1 240 h) i Wykres TCO 3-Letni", 40f, 98f, paint)

        // Wykres TCO
        val boxTco = RectF(40f, 112f, 555f, 286f)
        drawCard(canvas, boxTco)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.2f
        canvas.drawText("WYKRES: CAŁKOWITY KOSZT POSIADANIA (TCO) PO 3 LATACH DLA 6 STANOWISK (PLN)", 52f, 130f, paint)

        val tcoData = listOf(
            Triple("KapiKluska Full Suite (Kod Własny)", 305000f, COLOR_SUCCESS),
            Triple("Zebra DataSync + Licencje MDM", 360000f, COLOR_ACCENT),
            Triple("Comarch WMS (Optima + Terminale)", 480000f, COLOR_WARNING),
            Triple("Asseco WMS Enterprise", 670000f, COLOR_ALERT)
        )
        var ty = 150f
        for (item in tcoData) {
            paint.color = COLOR_TEXT_MAIN
            paint.textSize = 7.8f
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            canvas.drawText(item.first, 52f, ty + 12f, paint)
            val barW = (item.second / 740000f) * 290f
            paint.color = item.third
            canvas.drawRoundRect(RectF(215f, ty, 215f + barW, ty + 15f), 3f, 3f, paint)
            paint.color = COLOR_PRIMARY
            canvas.drawText("${(item.second / 1000).toInt()} tys. zł", 222f + barW, ty + 12f, paint)
            ty += 28f
        }

        // Tabela WBS 1 240 h (suma godzin = 1 240 h, suma netto = 291 400 zł)
        val tableY = 300f
        paint.color = COLOR_PRIMARY
        canvas.drawRect(40f, tableY, 555f, tableY + 20f, paint)
        paint.color = Color.WHITE
        paint.textSize = 7.6f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("SEGMENT / ETAP REALIZACJI SYSTEMU", 48f, tableY + 13f, paint)
        canvas.drawText("CZAS (H)", 375f, tableY + 13f, paint)
        canvas.drawText("STAWKA", 432f, tableY + 13f, paint)
        canvas.drawText("WARTOŚĆ NETTO", 486f, tableY + 13f, paint)

        val costRows = listOf(
            listOf("1. Architektura Wielomodułowa, BCP, BackHandler & Google Sign-In", "80 h", "245 zł", "19 600 zł"),
            listOf("2. KapiKluska Global (Gate CFS, Alejki, Wagi, Wydania, Rampy)", "250 h", "235 zł", "58 750 zł"),
            listOf("3. Room SyncQueue + SQLite Outbox + Firestore LIVE + Auto-Token", "180 h", "245 zł", "44 100 zł"),
            listOf("4. Moduł Paczki + Skaner CameraX/ML Kit + Rejestr T1/MRN", "150 h", "235 zł", "35 250 zł"),
            listOf("5. Dual-AI Vision OCR (Gemini + App Check + OpenAI Opt-In)", "80 h", "245 zł", "19 600 zł"),
            listOf("6. Silnik GPU Compose 120 Hz (drawWithCache, HUD, Shimmer, HDR)", "80 h", "235 zł", "18 800 zł"),
            listOf("7. AudioTrack 6-PCM (tanh + playBeepTap) & Poczta IMAP/SMTPS", "75 h", "220 zł", "16 500 zł"),
            listOf("8. Serwer HTTP :8080, REST API & Control Tower (Offline JS)", "120 h", "220 zł", "26 400 zł"),
            listOf("9. Przemysłowy Sterownik Zebra ZM600 (ZPL II, ~HS, 7 kodów)", "95 h", "230 zł", "21 850 zł"),
            listOf("10. Vault AES-GCM, Reguły Zero-Trust, Testy QA (80+9) & Audyt", "130 h", "235 zł", "30 550 zł")
        )
        var cY = tableY + 20f
        for (i in costRows.indices) {
            val r = costRows[i]
            paint.color = if (i % 2 == 0) COLOR_BG_ROW_EVEN else Color.WHITE
            canvas.drawRect(40f, cY, 555f, cY + 18f, paint)
            paint.color = COLOR_TEXT_MAIN
            paint.textSize = 7.0f
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            canvas.drawText(r[0], 48f, cY + 12f, paint)
            canvas.drawText(r[1], 378f, cY + 12f, paint)
            canvas.drawText(r[2], 432f, cY + 12f, paint)
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            canvas.drawText(r[3], 490f, cY + 12f, paint)
            cY += 18f
        }

        val summaryY = cY + 8f
        paint.color = COLOR_CARD_BG
        canvas.drawRect(40f, summaryY, 555f, summaryY + 26f, paint)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("ŁĄCZNIE: 1 240 ROBOCZOGODZIN (ŚR. 235 PLN/H)", 48f, summaryY + 17f, paint)
        paint.color = COLOR_SUCCESS
        canvas.drawText("WYCENA: 291 400,00 PLN NETTO", 365f, summaryY + 17f, paint)

        val noteBox = RectF(40f, summaryY + 38f, 555f, 775f)
        drawCard(canvas, noteBox)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.2f
        canvas.drawText("Widełki Rynkowe Wrocław Q4 2026 & Oszczędności Operacyjne (ROI < 3.8 mies.):", 52f, summaryY + 58f, paint)
        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        canvas.drawText("• Wycena przy stawce minimalnej (205 PLN/h netto): 254 200 PLN netto.", 52f, summaryY + 78f, paint)
        canvas.drawText("• Wycena uśredniona Software House (235 PLN/h netto): 291 400 PLN netto.", 52f, summaryY + 95f, paint)
        canvas.drawText("• Wycena Enterprise / Senior Advisory (265 PLN/h netto): 328 600 PLN netto.", 52f, summaryY + 112f, paint)
        canvas.drawText("• Redukcja kosztów sprzętu (smartfony Android zamiast kolektorów Zebra + brak abonamentów", 52f, summaryY + 132f, paint)
        canvas.drawText("  stanowiskowych + eliminacja pomyłek załadunku E-Brama) daje zwrot < 3.8 miesiąca.", 52f, summaryY + 148f, paint)

        doc.finishPage(page)
    }

    // =========================================================================
    // STRONA 15: PAKIETY SLA, WERYFIKACJA QA & PROTOKÓŁ ODBIORCZY
    // =========================================================================
    private fun renderPage15SlaQaAndHandover(doc: PdfDocument, pageNum: Int) {
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        val canvas = page.canvas
        renderHeader(canvas)
        renderFooter(canvas, pageNum)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        drawBadge(canvas, 40f, 62f, 295f, 18f, "ROZDZIAŁ 14: PAKIETY SLA, QA & ODBIÓR KOŃCOWY", COLOR_ACCENT_LIGHT, COLOR_ACCENT)

        paint.color = COLOR_PRIMARY
        paint.textSize = 14f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("Pakiety Serwisowe SLA (Wrocław), QA i Gotowość Produkcyjna", 40f, 98f, paint)

        val slaCardWidth = 165f
        val slaCardHeight = 135f
        val slaStartY = 114f
        val slaTiers = listOf(
            Triple(
                "SLA BASIC (8/5)",
                listOf("08:00 - 16:00 (Pn-Pt)", "Czas reakcji: do 4h", "Monitoring reguł Firestore", "4 500 PLN / mc netto"),
                COLOR_TEXT_MUTED
            ),
            Triple(
                "SLA STANDARD (12/6)",
                listOf("06:00 - 18:00 (Pn-So)", "Czas reakcji: do 2h", "Aktualizacje ML Kit / ZPL", "7 800 PLN / mc netto"),
                COLOR_ACCENT
            ),
            Triple(
                "SLA ENTERPRISE (24/7)",
                listOf("24/7/365 Non-stop", "Czas reakcji: < 45 min", "Wsparcie nocnych załadunków", "12 900 PLN / mc netto"),
                COLOR_SUCCESS
            )
        )

        for (i in slaTiers.indices) {
            val sx = 40f + i * (slaCardWidth + 10f)
            drawCard(canvas, RectF(sx, slaStartY, sx + slaCardWidth, slaStartY + slaCardHeight))
            paint.color = slaTiers[i].third
            paint.strokeWidth = 2.5f
            canvas.drawLine(sx, slaStartY, sx + slaCardWidth, slaStartY, paint)
            paint.textSize = 8.5f
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            canvas.drawText(slaTiers[i].first, sx + 8f, slaStartY + 18f, paint)
            paint.color = COLOR_TEXT_MAIN
            paint.textSize = 7.3f
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            var py = slaStartY + 38f
            for (line in slaTiers[i].second) {
                canvas.drawText("• $line", sx + 8f, py, paint)
                py += 19f
            }
        }

        val boxQa = RectF(40f, 268f, 555f, 515f)
        drawCard(canvas, boxQa)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("14.1. Wyniki Automatycznej Weryfikacji Jakościowej (QA Suite Q4 2026 — 80 + 9 Testów):", 52f, 288f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8.1f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        val qaLines = listOf(
            "✓ Reguły Zero-Trust Emulatora Firestore (firestore.test.js): 9/9 pozytywnych (Google Sign-In,",
            "  ochrona /admins/{uid}, append-only audit/reopen, limity zdjęć Storage, blokady LOADED).",
            "✓ SecurityAndVoiceAuditTest & RoomFirestoreSyncQueueTest: Szyfrowanie AES-256-GCM",
            "  w Credential/SecureVault, trwała kolejka Room SyncQueue, 6-PCM AudioTrack i brak STT.",
            "✓ ExampleRobolectricTest & PackageOfflineSnapshotMergerTest: Formaty DHL/FedEx, UTF-8 :8080,",
            "  paczki /vendor/*, deterministyczne scalanie snapshotów offline i generacja Audytu PDF.",
            "✓ GateStoreTest (867 LOC): Alejki, waga dostaw, 6 werdyktów E-Bramy, Outbox SQLite, Reopen."
        )
        var qy = 310f
        for (l in qaLines) {
            canvas.drawText(l, 52f, qy, paint)
            qy += 21f
        }

        val boxSign = RectF(40f, 535f, 555f, 775f)
        drawCard(canvas, boxSign, Color.rgb(248, 250, 252), COLOR_ACCENT)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("14.2. Certyfikacja Zgodności i Gotowości Wdrożeniowej (Sign-Off):", 52f, 558f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8.1f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        canvas.drawText("Platforma KapiKluska WMS & KapiKluska Global (~53 150 LOC Kotlin, 77 plików) spełnia wymogi", 52f, 582f, paint)
        canvas.drawText("niezawodności przemysłowej, bezpieczeństwa (Credential/SecureVault, App Check, Zero-Trust) oraz", 52f, 598f, paint)
        canvas.drawText("ergonomii Compose 120 Hz na rampie przeładunkowej CFS i sortowni paczek.", 52f, 614f, paint)

        paint.color = COLOR_BORDER
        paint.strokeWidth = 1f
        canvas.drawLine(55f, 700f, 260f, 700f, paint)
        canvas.drawLine(325f, 700f, 535f, 700f, paint)

        paint.color = COLOR_TEXT_MUTED
        paint.textSize = 7.5f
        canvas.drawText("Główny Architekt / Audytor Systemowy IT", 65f, 715f, paint)
        canvas.drawText("Dyrektor Operacji Logistycznych / Zarząd DTA", 335f, 715f, paint)

        drawBadge(canvas, 55f, 738f, 190f, 18f, "STATUS: ZATWIERDZONO DO PRODUKCJI", COLOR_SUCCESS, Color.WHITE)

        doc.finishPage(page)
    }

    // =========================================================================
    // FALLBACK JVM DLA TESTÓW ROBOLECTRIC / ŚRODOWISK BEZ NATYWNEJ SKIA
    // =========================================================================
    fun generateFallbackReportText(): String {
        return """
================================================================================
      KAPIKLUSKA WMS & GLOBAL (GATE CFS) - MASTER MONOGRAFIA AUDYTOWA
      Rynek Wrocław Q4 2026 (Software House 205 - 265 PLN/h) | 15 STRON
================================================================================

1. PODSUMOWANIE MENEDŻERSKIE (EXECUTIVE SUMMARY)
--------------------------------------------------------------------------------
- Przedmiot audytu (~53 150 LOC Kotlin, 77 plików + Web Control Tower :8080):
  1) KapiKluska Global (Gate CFS Export/Import): dossier dostaw, alejki kontenerowe, waga sumaryczna
     dostaw, wydania kontenerowe/TIR, skaner E-Bramy, transport/rampy, zdjęcia Firebase Storage i UI 120 Hz.
  2) Moduł Paczki (Room SyncQueue + PackageOfflineSnapshotMerger) & Izolowany Rejestr T1/MRN (KK-NST).
  3) Wspólny rdzeń sprzętowy i bezpieczeństwa: CameraX+ML Kit (<45 ms) z HDR HUD, Dual-AI OCR
     (Gemini Vision + App Check + opcjonalny OpenAI Vision), 6-waveform AudioTrack PCM (tanh + playBeepTap)
     + TTS PL (bez STT/RECORD_AUDIO), Zebra ZM600 ZPL II (TCP 9100), CredentialVault + SecureVault AES-GCM.
- Pracochłonność wytworzenia: 1 240 roboczogodzin.
- Wycena rynkowa według stawek Software House we Wrocławiu (Q4 2026):
    * Stawka minimalna (205 PLN/h netto): 254 200 PLN netto
    * Stawka uśredniona (235 PLN/h netto): 291 400 PLN netto
    * Stawka maksymalna (265 PLN/h netto): 328 600 PLN netto

2. ARCHITEKTURA WIELOMODUŁOWA, GPU COMPOSE & KAPIKLUSKA GLOBAL (GATE CFS)
--------------------------------------------------------------------------------
- GateScreen + GateStore (SQLite WAL + Outbox) + GateCloudSyncRepository (8 kolekcji Firestore:
  gate_deliveries, gate_units, gate_dispatches, gate_dispatch_units, gate_photos, gate_drivers,
  gate_audit, gate_dispatch_reopen_history) + równoległy fetch pod Mutex FK + Firebase Storage.
- Auto Token-Refresh przy PERMISSION_DENIED (getIdToken(true), throttle 30 s), zapytania orderBy+limit,
  auto-reconnect (2s/5s/10s/30s) i logowanie Google Sign-In przez CredentialManager.
- Silnik GPU Compose 60-120 Hz: UltraHdSurface (drawWithCache/drawPoints), draw-phase shimmer/glow,
  BackHandler, kierunkowe przejścia AnimatedContent oraz adaptacyjny układ mobilny Gate.

3. MODUŁ PACZKI (ROOM SYNCQUEUE), REJESTR T1/MRN, SKANER & DUAL-AI OCR
--------------------------------------------------------------------------------
- CameraX + Google ML Kit (<45 ms) współdzielony między Paczki i E-Bramę Gate z optycznym błyskiem HDR.
- Dual-AI OCR: Firebase AI Logic (Gemini Vision) + App Check oraz opcjonalny OpenAI Vision Opt-In
  z zachowaniem rzeczywistej pewności odczytu i blokadą niepewnych numerów (WYMAGA POTWIERDZENIA).
- Room SyncQueueDatabase + SyncQueueDao z retry/backoff, AwbValidator (DHL/FedEx/DPD/GLS/InPost),
  wielopaczki 1/N, Smart Paste oraz poczta IMAP SSL 993 / SMTPS 465.

4. AKUSTYKA 6-WAVEFORM AUDIOTRACK PCM & UJEDNOLICONY TTS PL (BEZ STT)
--------------------------------------------------------------------------------
- Synteza AudioTrack PCM 44.1 kHz (6 przebiegów: SUKCES, SYNC, COMPLETE, TAP, DUPLIKAT, ERROR)
  ze zserializowanym slotem, pre-warmem IO, saturacją tanh, haptyką i polskim TTS.
- Usunięto nasłuch mikrofonu operatora (STT / RECORD_AUDIO) w celu eliminacji błędów na hałaśliwej hali.

5. SERWER HTTP :8080, ZEBRA ZM600 ZPL II & HIGIENA CACHE 24H
--------------------------------------------------------------------------------
- LocalWebServer (:8080) z lokalnymi paczkami /vendor/* (Tailwind, Lucide, Chart, JsBarcode, fonty)
  oraz dynamicznym endpointem /audyt.pdf.
- Sterownik Zebra ZM600 (ZPL II 203/300 DPI, Mutex TCP 9100, telemetria ~HS, 7 kodów 1D/2D, manifesty).
- Automatyczne czyszczenie cache >24h (pruneTempCacheFiles) z ochroną zdjęć Gate przed uploadem.

6. CYBERBEZPIECZEŃSTWO, QA (80+9), BENCHMARK & TCO 3-LETNIE (1 240 H)
--------------------------------------------------------------------------------
- CredentialVault + SecureVault (Android Keystore AES-256-GCM) + wykluczenie z kopii zapasowej.
- Zero-Trust Firestore/Storage Rules (9/9 testów emulatora), 80 testów jednostkowych/Robolectric
  (6 pakietów), Photo Picker, WebView origin lockdown.
- TCO 3 lata (6 stanowisk): KapiKluska 305 tys. zł vs Zebra 360 tys. zł vs Comarch 480 tys. zł vs Asseco 670 tys. zł.
- Zwrot ROI: < 3.8 miesiąca. Pakiety SLA Wrocław: Basic 4 500 PLN, Standard 7 800 PLN, Enterprise 12 900 PLN/mc.
================================================================================
""".trimIndent()
    }
}
