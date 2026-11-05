package com.example.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import java.io.File
import android.os.Handler
import android.os.Looper
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import com.example.ui.theme.*
import com.example.viewmodel.AppViewModel
import kotlinx.coroutines.flow.combine
import org.json.JSONArray
import org.json.JSONObject
import java.net.Inet4Address
import java.net.NetworkInterface

class WebAppBridge(
    private val viewModel: AppViewModel,
    private val context: Context,
    private val webViewProvider: () -> WebView?
) {
    @JavascriptInterface
    fun getPackagesJson(): String = viewModel.getPackagesJson()

    @JavascriptInterface
    fun getAuditLogsJson(): String = viewModel.getAuditLogsJson()

    @JavascriptInterface
    fun getOperatorName(): String {
        return viewModel.activeUser.value
    }

    @JavascriptInterface
    fun updatePackageStatus(id: String, newStatus: String, newDest: String) {
        viewModel.updatePackageStatusAndDest(id, newStatus, newDest)
    }

    @JavascriptInterface
    fun deletePackage(id: String) {
        viewModel.deletePackage(id)
    }

    @JavascriptInterface
    fun addManualPackage(awb: String, colli: Int, weight: Double, dest: String, status: String) {
        viewModel.addManualPackage(awb, colli, weight, dest, status)
    }

    @JavascriptInterface
    fun bulkUpdatePackages(idsJson: String, newStatus: String, newDest: String) {
        try {
            val array = JSONArray(idsJson)
            for (i in 0 until array.length()) {
                val id = array.getString(i)
                viewModel.updatePackageStatusAndDest(id, newStatus, newDest)
            }
            viewModel.speak("Zaktualizowano ${array.length()} przesyłek")
        } catch (e: Exception) {
            // ignore
        }
    }

    @JavascriptInterface
    fun bulkDeletePackages(idsJson: String) {
        try {
            val array = JSONArray(idsJson)
            for (i in 0 until array.length()) {
                val id = array.getString(i)
                viewModel.deletePackage(id)
            }
            viewModel.speak("Usunięto ${array.length()} przesyłek")
        } catch (e: Exception) {
            // ignore
        }
    }

    @JavascriptInterface
    fun logAuditAction(action: String, operator: String, details: String) {
        viewModel.addAuditLog(action, details, "Wykonane z Control Tower Web przez $operator")
    }

    @JavascriptInterface
    fun speakTTS(text: String) {
        viewModel.speak(text)
    }

    @JavascriptInterface
    fun showToast(msg: String) {
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    @JavascriptInterface
    fun triggerNativePrint(docTitle: String) {
        Handler(Looper.getMainLooper()).post {
            try {
                val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                val webView = webViewProvider()
                if (printManager != null && webView != null) {
                    val printAdapter = webView.createPrintDocumentAdapter(docTitle.ifBlank { "KapiKluska_WMS_Dokument" })
                    val printAttributes = PrintAttributes.Builder()
                        .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                        .setResolution(PrintAttributes.Resolution("res1", "default", 300, 300))
                        .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                        .build()
                    printManager.print(docTitle.ifBlank { "KapiKluska_WMS_Dokument" }, printAdapter, printAttributes)
                } else {
                    Toast.makeText(context, "Drukarka systemowa nie jest dostępna", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(context, "Błąd wydruku: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    @JavascriptInterface
    fun exportCsv(csvContent: String, filename: String) {
        try {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_SUBJECT, filename)
                putExtra(Intent.EXTRA_TEXT, csvContent)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(sendIntent, "Eksportuj plik CSV").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        } catch (e: Exception) {
            Toast.makeText(context, "Błąd udostępniania CSV: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    @JavascriptInterface
    fun exportJson(jsonContent: String, filename: String) {
        try {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_SUBJECT, filename)
                putExtra(Intent.EXTRA_TEXT, jsonContent)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(sendIntent, "Eksportuj kopię JSON").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        } catch (e: Exception) {
            Toast.makeText(context, "Błąd udostępniania JSON: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    @JavascriptInterface
    fun isNativeBridge(): Boolean = true
}

fun getDeviceLocalIp(): String {
    try {
        val interfaces = NetworkInterface.getNetworkInterfaces()
        while (interfaces.hasMoreElements()) {
            val networkInterface = interfaces.nextElement()
            val addresses = networkInterface.inetAddresses
            while (addresses.hasMoreElements()) {
                val address = addresses.nextElement()
                if (!address.isLoopbackAddress && address is Inet4Address) {
                    val ip = address.hostAddress ?: ""
                    if (ip.isNotBlank() && !ip.startsWith("127.")) {
                        return ip
                    }
                }
            }
        }
    } catch (e: Exception) {
        // ignore
    }
    return "Brak połączenia Wi-Fi"
}

fun shareAdminPanelHtmlFile(context: Context) {
    try {
        val assetContent = context.assets.open("admin_panel.html").bufferedReader().use { it.readText() }
        val exportFile = File(context.cacheDir, "KapiKluska_ControlTower_Web.html")
        exportFile.writeText(assetContent)
        val uri = androidx.core.content.FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            exportFile
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/html"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "KapiKluska Web Admin Panel Standalone")
            putExtra(Intent.EXTRA_TEXT, "Samodzielny plik panelu dyspozytorskiego WMS KapiKluska. Otwórz w przeglądarce Chrome/Edge na komputerze.")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Udostępnij plik panelu dyspozytora"))
    } catch (e: Exception) {
        Toast.makeText(context, "Błąd udostępniania pliku HTML: ${e.message}", Toast.LENGTH_SHORT).show()
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebAdminTab(viewModel: AppViewModel) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    var webViewInstance by remember { mutableStateOf<WebView?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var isFullscreen by remember { mutableStateOf(false) }
    var showLanDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    val currentUrl = "file:///android_asset/admin_panel.html"

    // Real-time synchronization: push update event to WebView whenever packages or logs change
    LaunchedEffect(webViewInstance) {
        combine(
            viewModel.inboundPackages,
            viewModel.historyPackages,
            viewModel.auditLogs
        ) { inbounds, history, logs ->
            Triple(inbounds.size, history.size, logs.size)
        }.collect {
            webViewInstance?.post {
                webViewInstance?.evaluateJavascript(
                    "if (window.onNativeDataUpdate) { window.onNativeDataUpdate(); }",
                    null
                )
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
    ) {
        // Górny pasek narzędziowy Web Admina (chowany w trybie pełnoekranowym)
        AnimatedVisibility(visible = !isFullscreen) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = SurfaceDark,
                border = BorderStroke(1.dp, BorderDark)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .background(NeonB25.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                                .border(1.dp, NeonB25, RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(NeonPaton, CircleShape)
                                )
                                Text(
                                    text = "CONTROL TOWER",
                                    color = NeonB25,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = 0.5.sp
                                )
                            }
                        }

                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = NeonPaton,
                                strokeWidth = 2.dp
                            )
                        }
                    }

                    // Przyciski akcji z dotykiem przystosowanym do rękawic (min 44-48 dp)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Szybkie wywołanie protokołu A4
                        IconButton(
                            onClick = {
                                webViewInstance?.evaluateJavascript(
                                    "if (window.openProtocolModalFromNative) { window.openProtocolModalFromNative(); }",
                                    null
                                )
                            },
                            modifier = Modifier.size(46.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Print,
                                contentDescription = "Drukuj protokół",
                                tint = NeonB10,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // Menu eksportu (CSV / JSON)
                        IconButton(
                            onClick = { showExportDialog = true },
                            modifier = Modifier.size(46.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = "Eksport danych",
                                tint = NeonZostaje,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // Centrum łączności LAN / Wi-Fi
                        IconButton(
                            onClick = { showLanDialog = true },
                            modifier = Modifier.size(46.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Wifi,
                                contentDescription = "Sieć LAN i dostęp",
                                tint = NeonPaton,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // Oficjalny Audyt Techniczny i Wycena PDF
                        IconButton(
                            onClick = { viewModel.generateAndOpenAuditPdf(context) },
                            modifier = Modifier.size(46.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = "Audyt i Wycena PDF",
                                tint = NeonB25,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // Przełącznik pełnego ekranu dla tabletów magazynowych
                        IconButton(
                            onClick = { isFullscreen = true },
                            modifier = Modifier.size(46.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Fullscreen,
                                contentDescription = "Pełny ekran",
                                tint = TextPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // Wymuś Odświeżenie
                        IconButton(
                            onClick = { webViewInstance?.reload() },
                            modifier = Modifier.size(46.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Odśwież",
                                tint = TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        // Pływający przycisk wyjścia z trybu pełnoekranowego
        if (isFullscreen) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                contentAlignment = Alignment.TopEnd
            ) {
                Surface(
                    onClick = { isFullscreen = false },
                    shape = RoundedCornerShape(20.dp),
                    color = SurfaceDark.copy(alpha = 0.9f),
                    border = BorderStroke(1.dp, NeonB25.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Filled.FullscreenExit,
                            contentDescription = "Wyjdź z pełnego ekranu",
                            tint = NeonB25,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            "ZAMKNIJ PEŁNY EKRAN",
                            fontSize = 10.sp,
                            color = NeonB25,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            }
        }

        // Kontener z widokiem WebView
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            allowFileAccess = true
                            allowContentAccess = true
                            @Suppress("DEPRECATION")
                            allowFileAccessFromFileURLs = true
                            @Suppress("DEPRECATION")
                            allowUniversalAccessFromFileURLs = true
                            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                            loadWithOverviewMode = true
                            useWideViewPort = true
                            builtInZoomControls = true
                            displayZoomControls = false
                            cacheMode = WebSettings.LOAD_DEFAULT
                        }
                        setBackgroundColor(android.graphics.Color.parseColor("#06090E"))

                        // Dodanie mostka JavaScript ze wsparciem druku i eksportu
                        addJavascriptInterface(WebAppBridge(viewModel, ctx) { webViewInstance }, "AndroidBridge")

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                isLoading = newProgress < 100
                            }
                            override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                                android.util.Log.d("WebAdminJS", "${consoleMessage?.message()} [line: ${consoleMessage?.lineNumber()}]")
                                return true
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, url: String?) {
                                isLoading = false
                                view?.evaluateJavascript(
                                    "if (window.onNativeDataUpdate) { window.onNativeDataUpdate(); }",
                                    null
                                )
                            }
                        }
                        loadUrl(currentUrl)
                        webViewInstance = this
                    }
                },
                update = { webView ->
                    webViewInstance = webView
                }
            )
        }
    }

    // Modal: Centrum Łączności LAN / Dostęp Biurowy
    if (showLanDialog) {
        val deviceIp = remember { getDeviceLocalIp() }
        Dialog(onDismissRequest = { showLanDialog = false }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                border = BorderStroke(1.dp, NeonPaton),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Wifi, contentDescription = null, tint = NeonPaton, modifier = Modifier.size(22.dp))
                            Text(
                                "CENTRUM ŁĄCZNOŚCI WMS",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                        IconButton(
                            onClick = { showLanDialog = false },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Zamknij", tint = TextSecondary)
                        }
                    }

                    HorizontalDivider(color = BorderDark)

                    Text(
                        "Dostęp do Control Tower z komputerów w sieci magazynowej:",
                        fontSize = 11.sp,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )

                    // Karta IP urządzenia
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DarkBackground, RoundedCornerShape(10.dp))
                            .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                            .padding(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("LOKALNY ADRES IP TEGO SKANERA:", fontSize = 9.sp, color = TextSecondary, fontWeight = FontWeight.Bold)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    deviceIp,
                                    fontSize = 14.sp,
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                    fontWeight = FontWeight.Black,
                                    color = NeonPaton
                                )
                                TextButton(
                                    onClick = {
                                        clipboardManager.setText(AnnotatedString(deviceIp))
                                        Toast.makeText(context, "Skopiowano adres IP: $deviceIp", Toast.LENGTH_SHORT).show()
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Text("KOPIUJ IP", fontSize = 10.sp, color = NeonB25, fontWeight = FontWeight.Black)
                                }
                            }
                        }
                    }

                    // Karta Serwera HTTP w sieci lokalnej LAN / Wi-Fi
                    val lanHttpUrl = if (deviceIp != "Brak połączenia Wi-Fi") "http://$deviceIp:8080/" else "http://localhost:8080/"
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DarkBackground, RoundedCornerShape(10.dp))
                            .border(1.dp, NeonPaton.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                            .padding(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("SERWER HTTP DLA KOMPUTERA PC (LAN):", fontSize = 9.sp, color = NeonPaton, fontWeight = FontWeight.Black)
                                Box(
                                    modifier = Modifier
                                        .background(NeonZostaje.copy(alpha = 0.2f), RoundedCornerShape(4.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text("PORT 8080 AKTYWNY", color = NeonZostaje, fontSize = 8.sp, fontWeight = FontWeight.Black)
                                }
                            }
                            Text(
                                lanHttpUrl,
                                fontSize = 12.sp,
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                fontWeight = FontWeight.Black,
                                color = Color.White
                            )
                            Text(
                                "Wpisz ten adres w przeglądarce Chrome/Edge na komputerze w tej samej sieci Wi-Fi.",
                                fontSize = 9.5.sp,
                                color = TextSecondary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Button(
                                    onClick = {
                                        clipboardManager.setText(AnnotatedString(lanHttpUrl))
                                        Toast.makeText(context, "Skopiowano adres LAN: $lanHttpUrl", Toast.LENGTH_SHORT).show()
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonPaton),
                                    modifier = Modifier.weight(1f).height(38.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Icon(Icons.Filled.ContentCopy, null, tint = Color.Black, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("KOPIUJ ADRES", color = Color.Black, fontSize = 9.5.sp, fontWeight = FontWeight.Black)
                                }

                                Button(
                                    onClick = {
                                        try {
                                            val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(lanHttpUrl)).apply {
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                            context.startActivity(browserIntent)
                                        } catch (e: Exception) {
                                            Toast.makeText(context, "Błąd otwierania przeglądarki", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonB25),
                                    modifier = Modifier.weight(1f).height(38.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Icon(Icons.Filled.OpenInBrowser, null, tint = Color.Black, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("OTWÓRZ", color = Color.Black, fontSize = 9.5.sp, fontWeight = FontWeight.Black)
                                }
                            }
                        }
                    }

                    // Samodzielny plik HTML dla dyspozytora na PC
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DarkBackground, RoundedCornerShape(10.dp))
                            .border(1.dp, NeonZostaje.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                            .padding(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("SAMODZIELNY PLIK HTML PANELU DYSPEDYTORSKIEGO:", fontSize = 9.sp, color = NeonZostaje, fontWeight = FontWeight.Black)
                            Text(
                                "Wyślij gotowy plik HTML na swój e-mail lub komputer. Otworzysz go natychmiast w Chrome/Edge bez potrzeby połączenia z serwerem!",
                                fontSize = 9.5.sp,
                                color = TextSecondary,
                                lineHeight = 13.sp
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Button(
                                    onClick = {
                                        viewModel.sendAdminPanelHtmlViaEmail(context)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje),
                                    modifier = Modifier.weight(1.2f).height(38.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Icon(Icons.Filled.Email, null, tint = Color.Black, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("WYŚLIJ NA E-MAIL", color = Color.Black, fontWeight = FontWeight.Black, fontSize = 9.5.sp)
                                }

                                Button(
                                    onClick = {
                                        shareAdminPanelHtmlFile(context)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = SurfaceDark),
                                    border = BorderStroke(1.dp, NeonZostaje),
                                    modifier = Modifier.weight(1f).height(38.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Icon(Icons.Filled.Share, null, tint = NeonZostaje, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("UDOSTĘPNIJ", color = NeonZostaje, fontWeight = FontWeight.Black, fontSize = 9.5.sp)
                                }
                            }
                        }
                    }

                    // Informacja o wbudowanej zakładce
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SurfaceDark, RoundedCornerShape(8.dp))
                            .padding(8.dp)
                    ) {
                        Text(
                            "💡 Wskazówka: Na telefonie/skanerze cały panel Control Tower jest dostępny bezpośrednio w 5. zakładce 'WEB ADMIN' na dolnym pasku nawigacji.",
                            fontSize = 9.sp,
                            color = TextSecondary,
                            lineHeight = 12.sp
                        )
                    }

                    // Informacje o wersji Standalone (Plik HTML dla dyspozytora)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DarkBackground, RoundedCornerShape(10.dp))
                            .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                            .padding(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("SAMODZIELNY PLIK HTML PANELU DYSPEDYTORSKIEGO:", fontSize = 9.sp, color = TextSecondary, fontWeight = FontWeight.Bold)
                            Text(
                                "Możesz wyeksportować i wysłać plik HTML panelu bezpośrednio na komputer dyspozytora. Działa w każdej przeglądarce Chrome/Edge z pełnym wsparciem druku A4.",
                                fontSize = 10.sp,
                                color = TextSecondary,
                                lineHeight = 13.sp
                            )
                            Button(
                                onClick = {
                                    shareAdminPanelHtmlFile(context)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = SurfaceDark),
                                border = BorderStroke(1.dp, NeonZostaje),
                                modifier = Modifier.fillMaxWidth().height(38.dp),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = null, tint = NeonZostaje, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                        }
                    }

                    // Audyt Techniczny & Wycena Rynkowa (Wrocław 2026)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DarkBackground, RoundedCornerShape(10.dp))
                            .border(1.dp, NeonB25.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                            .padding(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("AUDYT TECHNICZNY & WYCENA RYNKOWA (PDF):", fontSize = 9.sp, color = NeonB25, fontWeight = FontWeight.Black)
                                Box(
                                    modifier = Modifier
                                        .background(NeonB25.copy(alpha = 0.2f), RoundedCornerShape(4.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text("680 h | ~149 600 PLN", color = NeonB25, fontSize = 8.sp, fontWeight = FontWeight.Black)
                                }
                            }
                            Text(
                                "Kompletny audyt 7 segmentów WMS, benchmarking (Comarch, Asseco, DataSync) oraz kosztorys stawek wrocławskich.",
                                fontSize = 9.5.sp,
                                color = TextSecondary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Button(
                                    onClick = {
                                        viewModel.generateAndOpenAuditPdf(context)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonB25),
                                    modifier = Modifier.weight(1f).height(38.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                                ) {
                                    Icon(Icons.Filled.Download, null, tint = Color.Black, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("POBIERZ PDF", color = Color.Black, fontWeight = FontWeight.Black, fontSize = 9.5.sp)
                                }

                                Button(
                                    onClick = {
                                        viewModel.sendAuditPdfViaEmail(context)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = SurfaceDark),
                                    border = BorderStroke(1.dp, NeonZostaje),
                                    modifier = Modifier.weight(1.2f).height(38.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                                ) {
                                    Icon(Icons.Filled.Email, null, tint = NeonZostaje, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("WYŚLIJ NA E-MAIL", color = NeonZostaje, fontWeight = FontWeight.Black, fontSize = 9.5.sp)
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { showLanDialog = false },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, BorderDark)
                    ) {
                        Text("ZAMKNIJ", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    // Modal: Szybki Eksport Danych (CSV / JSON)
    if (showExportDialog) {
        Dialog(onDismissRequest = { showExportDialog = false }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                border = BorderStroke(1.dp, NeonZostaje),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, tint = NeonZostaje, modifier = Modifier.size(22.dp))
                            Text(
                                "EKSPORT DANYCH WMS",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                        IconButton(
                            onClick = { showExportDialog = false },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Zamknij", tint = TextSecondary)
                        }
                    }

                    HorizontalDivider(color = BorderDark)

                    Text(
                        "Wybierz format eksportu bieżącego stanu magazynu:",
                        fontSize = 11.sp,
                        color = TextSecondary
                    )

                    // Przycisk Eksport CSV
                    Button(
                        onClick = {
                            showExportDialog = false
                            webViewInstance?.evaluateJavascript(
                                "if (window.exportCsvFromNative) { window.exportCsvFromNative(); }",
                                null
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Filled.Description, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("EKSPORTUJ ARKUSZ CSV (EXCEL)", color = Color.Black, fontWeight = FontWeight.Black, fontSize = 11.sp)
                    }

                    // Przycisk Eksport JSON
                    Button(
                        onClick = {
                            showExportDialog = false
                            webViewInstance?.evaluateJavascript(
                                "if (window.exportJsonFromNative) { window.exportJsonFromNative(); }",
                                null
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonB10),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Filled.FileDownload, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("EKSPORTUJ KOPIĘ JSON (BACKUP)", color = Color.Black, fontWeight = FontWeight.Black, fontSize = 11.sp)
                    }

                    // Przycisk Protokół A4
                    Button(
                        onClick = {
                            showExportDialog = false
                            webViewInstance?.evaluateJavascript(
                                "if (window.openProtocolModalFromNative) { window.openProtocolModalFromNative(); }",
                                null
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SurfaceDark),
                        border = BorderStroke(1.dp, NeonB25),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = null, tint = NeonB25, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("OTWÓRZ PROTOKÓŁ ZDAWCZY A4", color = NeonB25, fontWeight = FontWeight.Black, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

