package com.example.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.ui.theme.*
import com.example.viewmodel.AppViewModel
import kotlinx.coroutines.flow.combine
import org.json.JSONArray
import org.json.JSONObject

class WebAppBridge(
    private val viewModel: AppViewModel,
    private val context: Context
) {
    @JavascriptInterface
    fun getPackagesJson(): String {
        return try {
            val inbounds = viewModel.inboundPackages.value
            val history = viewModel.historyPackages.value
            val combined = (inbounds + history).distinctBy { it.id }
            val array = JSONArray()
            combined.forEach { p ->
                val obj = JSONObject()
                obj.put("id", p.id)
                obj.put("awb", p.awb)
                obj.put("colli", p.colli ?: 1)
                obj.put("weight", p.weight ?: 0.0)
                obj.put("dest", p.dest)
                obj.put("status", p.status)
                obj.put("scanned", p.scanned)
                obj.put("carrier", if (com.example.data.AwbValidator.isFedEx(p.awb)) "FEDEX" else "DHL")
                obj.put("historyTime", p.historyTime ?: "")
                obj.put("operator", viewModel.activeUser.value)
                obj.put("createdAt", p.dateIn)
                array.put(obj)
            }
            array.toString()
        } catch (e: Exception) {
            "[]"
        }
    }

    @JavascriptInterface
    fun getAuditLogsJson(): String {
        return try {
            val logs = viewModel.auditLogs.value
            val array = JSONArray()
            logs.take(100).forEach { l ->
                val obj = JSONObject()
                obj.put("id", l.id)
                obj.put("action", l.type)
                obj.put("operator", l.user)
                obj.put("timestamp", l.timestamp)
                obj.put("details", if (l.details.isNotBlank()) "${l.message} - ${l.details}" else l.message)
                array.put(obj)
            }
            array.toString()
        } catch (e: Exception) {
            "[]"
        }
    }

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
    fun isNativeBridge(): Boolean = true
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebAdminTab(viewModel: AppViewModel) {
    val context = LocalContext.current
    var webViewInstance by remember { mutableStateOf<WebView?>(null) }
    var isLoading by remember { mutableStateOf(true) }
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
        // Górny pasek narzędziowy Web Admina
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = SurfaceDark,
            border = androidx.compose.foundation.BorderStroke(1.dp, BorderDark)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .background(NeonB25.copy(alpha = 0.2f), RoundedCornerShape(4.dp))
                            .border(1.dp, NeonB25, RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "CONTROL TOWER WEB",
                            color = NeonB25,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black
                        )
                    }

                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = NeonPaton,
                            strokeWidth = 2.dp
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Przycisk Wymuś Odświeżenie
                    IconButton(
                        onClick = {
                            webViewInstance?.reload()
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Odśwież",
                            tint = TextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    // Przycisk Udostępnij / Eksportuj plik HTML
                    IconButton(
                        onClick = {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "KapiKluska Web Admin Panel HTML")
                                putExtra(
                                    Intent.EXTRA_TEXT,
                                    "Panel Web WMS KapiKluska: Otwórz plik KapiKluska_Web_Admin_Standalone.html w dowolnej przeglądarce na PC lub wgraj na hosting (Firebase / Netlify / Vercel)."
                                )
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Udostępnij Panel Web"))
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = "Udostępnij",
                            tint = NeonPaton,
                            modifier = Modifier.size(18.dp)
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
                        setBackgroundColor(android.graphics.Color.parseColor("#090D16"))

                        // Dodanie mostka JavaScript
                        addJavascriptInterface(WebAppBridge(viewModel, ctx), "AndroidBridge")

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
                                // Notify Web page that native bridge is active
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
}
