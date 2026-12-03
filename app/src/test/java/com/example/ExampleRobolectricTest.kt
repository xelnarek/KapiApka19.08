package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("KapiKluska", appName)
  }

  @Test
  fun `verify AppViewModel instantiation`() {
    val application = ApplicationProvider.getApplicationContext<android.app.Application>()
    val viewModel = com.example.viewmodel.AppViewModel(application)
    org.junit.Assert.assertNotNull(viewModel)
    org.junit.Assert.assertEquals(8080, viewModel.localWebServerPort)
  }

  @Test
  fun `verify AuditReportPdfGenerator produces valid file`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val pdfFile = com.example.util.AuditReportPdfGenerator.generateAuditReportPdf(context)
    org.junit.Assert.assertTrue(pdfFile.exists())
    org.junit.Assert.assertTrue("PDF file size should be > 1024 bytes", pdfFile.length() > 1024)
  }

  @Test
  fun `verify admin panel HTML and offline vendor assets are valid`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val html = context.assets.open("admin_panel.html").bufferedReader().use { it.readText() }
    org.junit.Assert.assertTrue(html.contains("<div class=\"flex items-center gap-2 shrink-0\">"))
    org.junit.Assert.assertTrue(html.contains("status === 'ONLINE'"))
    org.junit.Assert.assertTrue(html.contains("/api/bulk_update"))
    org.junit.Assert.assertTrue(html.contains("escapeHtml("))
    org.junit.Assert.assertTrue(html.contains("15 stron"))
    org.junit.Assert.assertFalse(html.contains("12 stron"))

    listOf(
      "vendor/tailwindcss.js",
      "vendor/lucide.min.js",
      "vendor/chart.umd.min.js",
      "vendor/JsBarcode.all.min.js",
      "vendor/fonts/plus_jakarta_sans.ttf",
      "vendor/fonts/jetbrains_mono.ttf"
    ).forEach { assetPath ->
      context.assets.open(assetPath).use { stream ->
        org.junit.Assert.assertTrue("Asset $assetPath should not be empty", stream.available() > 0)
      }
    }
  }

  @Test
  fun `verify LocalWebServer handles UTF8 bulk POST and vendor routes without stalling`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val updates = mutableListOf<Triple<String, String, String>>()
    val added = mutableListOf<String>()
    val testPort = java.net.ServerSocket(0).use { it.localPort }

    val server = com.example.service.LocalWebServer(
      context = context,
      port = testPort,
      packagesJsonProvider = { "[]" },
      logsJsonProvider = { "[]" },
      onUpdateStatus = { id, status, dest -> updates.add(Triple(id, status, dest)) },
      onDeletePackage = {},
      onAddPackage = { awb, _, _, _, _ -> added.add(awb) }
    )
    server.start()
    try {
      // Wait briefly for server socket bind
      var attempts = 0
      while (!server.isRunning && attempts < 20) {
        Thread.sleep(50)
        attempts++
      }
      org.junit.Assert.assertTrue("LocalWebServer should be running", server.isRunning)

      // Test UTF-8 POST /api/bulk_update (Polish diacritics ensure byte-length != char-length)
      val updateConn = java.net.URL("http://127.0.0.1:$testPort/api/bulk_update").openConnection() as java.net.HttpURLConnection
      updateConn.requestMethod = "POST"
      updateConn.connectTimeout = 2000
      updateConn.readTimeout = 2000
      updateConn.doOutput = true
      updateConn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
      val payload = """{"ids":["1234567890"],"status":"ZOSTAJE","dest":"ŻÓŁĆ-PATON"}""".toByteArray(Charsets.UTF_8)
      updateConn.outputStream.use { it.write(payload) }
      org.junit.Assert.assertEquals(200, updateConn.responseCode)
      updateConn.disconnect()

      org.junit.Assert.assertEquals(1, updates.size)
      org.junit.Assert.assertEquals("ŻÓŁĆ-PATON", updates.first().third)

      // Test /vendor asset serving
      val vendorConn = java.net.URL("http://127.0.0.1:$testPort/vendor/lucide.min.js").openConnection() as java.net.HttpURLConnection
      vendorConn.connectTimeout = 2000
      vendorConn.readTimeout = 2000
      org.junit.Assert.assertEquals(200, vendorConn.responseCode)
      org.junit.Assert.assertTrue(vendorConn.contentType.contains("application/javascript"))
      vendorConn.disconnect()

      // Test /audyt.pdf endpoint serves dynamic Full Suite audit content
      val auditConn = java.net.URL("http://127.0.0.1:$testPort/audyt.pdf").openConnection() as java.net.HttpURLConnection
      auditConn.connectTimeout = 4000
      auditConn.readTimeout = 4000
      org.junit.Assert.assertEquals(200, auditConn.responseCode)
      val auditBytes = auditConn.inputStream.use { it.readBytes() }
      org.junit.Assert.assertTrue("Audit response must be non-empty", auditBytes.size > 500)
      auditConn.disconnect()
    } finally {
      server.stop()
    }
  }

  @Test
  fun `verify AwbValidator detects DHL and FedEx across supported AWB lengths`() {
    val dhl10 = "1234567890"
    val fedex12 = "123456789012"
    val fedex15 = "123456789012345"
    val fedex20 = "12345678901234567890"
    val fedex22 = "1234567890123456789012"

    org.junit.Assert.assertTrue(com.example.data.AwbValidator.isDhl(dhl10))
    org.junit.Assert.assertFalse(com.example.data.AwbValidator.isFedEx(dhl10))

    listOf(fedex12, fedex15, fedex20, fedex22).forEach { awb ->
      org.junit.Assert.assertTrue("Expected FedEx match for $awb", com.example.data.AwbValidator.isFedEx(awb))
      org.junit.Assert.assertFalse("Expected non-DHL match for $awb", com.example.data.AwbValidator.isDhl(awb))
    }
  }

  @Test
  fun `verify AppViewModel processing and diagnostic flags`() {
    val application = ApplicationProvider.getApplicationContext<android.app.Application>()
    val viewModel = com.example.viewmodel.AppViewModel(application)

    org.junit.Assert.assertFalse(viewModel.isScanProcessing.value)
    org.junit.Assert.assertFalse(viewModel.isReportProcessing.value)
    org.junit.Assert.assertFalse(viewModel.isGeneratingAuditPdf.value)
    org.junit.Assert.assertFalse(viewModel.isSendingReportEmail.value)

    viewModel.runSystemTests()
    val runningResults = viewModel.testResults.value
    org.junit.Assert.assertEquals(6, runningResults.size)
    org.junit.Assert.assertTrue(runningResults.all { it.status == "RUNNING" })
  }

  @Test
  fun `verify LocalWebServer recovers onto fallback port when primary port is occupied`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    java.net.ServerSocket(0).use { blocker ->
      val occupiedPort = blocker.localPort
      var reportedRunning = false
      var reportedPort = -1
      val server = com.example.service.LocalWebServer(
        context = context,
        port = occupiedPort,
        packagesJsonProvider = { "[]" },
        logsJsonProvider = { "[]" },
        onStateChanged = { running, boundPort ->
          reportedRunning = running
          reportedPort = boundPort
        }
      )
      server.start()
      try {
        var attempts = 0
        while (!server.isRunning && attempts < 30) {
          Thread.sleep(50)
          attempts++
        }
        org.junit.Assert.assertTrue("LocalWebServer should bind to a fallback port", server.isRunning)
        org.junit.Assert.assertTrue(reportedRunning)
        org.junit.Assert.assertTrue("Fallback port should differ from occupied port", server.activePort != occupiedPort)
        org.junit.Assert.assertEquals(server.activePort, reportedPort)

        val statusConn = java.net.URL("http://127.0.0.1:${server.activePort}/api/status").openConnection() as java.net.HttpURLConnection
        statusConn.connectTimeout = 2000
        statusConn.readTimeout = 2000
        org.junit.Assert.assertEquals(200, statusConn.responseCode)
        statusConn.disconnect()
      } finally {
        server.stop()
      }
    }
  }

  @Test
  fun `verify LocalWebServer Gate CFS and T1 Customs routes`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val testPort = java.net.ServerSocket(0).use { it.localPort }
    var receivedGateAction = ""
    var receivedT1Action = ""

    val server = com.example.service.LocalWebServer(
      context = context,
      port = testPort,
      packagesJsonProvider = { "[]" },
      logsJsonProvider = { "[]" },
      gateStateJsonProvider = { "{\"stats\":{\"openDeliveries\":3,\"stagingUnits\":12}}" },
      gatePhotoBytesProvider = { photoId -> if (photoId == "sample") byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()) else null },
      gateCsvProvider = { "TYP,REFERENCJA,KIEROWCA\nDELIVERY,DEL-1,Jan" },
      onGateAction = { action, payload ->
        receivedGateAction = action
        200 to "{\"ok\":true,\"action\":\"" + action + "\"}"
      },
      t1StateJsonProvider = { "{\"syncState\":\"OK\",\"records\":[]}" },
      onT1Action = { action, payload ->
        receivedT1Action = action
        200 to "{\"ok\":true,\"action\":\"" + action + "\"}"
      }
    )
    server.start()
    try {
      var attempts = 0
      while (!server.isRunning && attempts < 20) {
        Thread.sleep(50)
        attempts++
      }
      org.junit.Assert.assertTrue("LocalWebServer should be running", server.isRunning)

      val statusConn = java.net.URL("http://127.0.0.1:" + testPort + "/api/status").openConnection() as java.net.HttpURLConnection
      statusConn.connectTimeout = 2000
      statusConn.readTimeout = 2000
      val statusBody = statusConn.inputStream.bufferedReader().use { it.readText() }
      org.junit.Assert.assertTrue(statusBody.contains("gateSupported"))
      org.junit.Assert.assertTrue(statusBody.contains("t1Supported"))
      statusConn.disconnect()

      val gateConn = java.net.URL("http://127.0.0.1:" + testPort + "/api/gate/state").openConnection() as java.net.HttpURLConnection
      val gateBody = gateConn.inputStream.bufferedReader().use { it.readText() }
      org.junit.Assert.assertTrue(gateBody.contains("openDeliveries"))
      gateConn.disconnect()

      val csvConn = java.net.URL("http://127.0.0.1:" + testPort + "/api/gate/export.csv").openConnection() as java.net.HttpURLConnection
      val csvBody = csvConn.inputStream.bufferedReader().use { it.readText() }
      org.junit.Assert.assertTrue(csvBody.contains("TYP,REFERENCJA"))
      csvConn.disconnect()

      val photoConn = java.net.URL("http://127.0.0.1:" + testPort + "/api/gate/photo?id=sample").openConnection() as java.net.HttpURLConnection
      org.junit.Assert.assertEquals(200, photoConn.responseCode)
      org.junit.Assert.assertEquals("image/jpeg", photoConn.contentType)
      photoConn.disconnect()

      val gateActionConn = java.net.URL("http://127.0.0.1:" + testPort + "/api/gate/action").openConnection() as java.net.HttpURLConnection
      gateActionConn.requestMethod = "POST"
      gateActionConn.doOutput = true
      gateActionConn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
      gateActionConn.outputStream.use { it.write("{\"action\":\"update_delivery_dossier\",\"deliveryId\":\"del-1\"}".toByteArray(Charsets.UTF_8)) }
      org.junit.Assert.assertEquals(200, gateActionConn.responseCode)
      gateActionConn.disconnect()
      org.junit.Assert.assertEquals("update_delivery_dossier", receivedGateAction)

      val t1Conn = java.net.URL("http://127.0.0.1:" + testPort + "/api/t1").openConnection() as java.net.HttpURLConnection
      val t1Body = t1Conn.inputStream.bufferedReader().use { it.readText() }
      org.junit.Assert.assertTrue(t1Body.contains("syncState"))
      t1Conn.disconnect()

      val t1ActionConn = java.net.URL("http://127.0.0.1:" + testPort + "/api/t1/action").openConnection() as java.net.HttpURLConnection
      t1ActionConn.requestMethod = "POST"
      t1ActionConn.doOutput = true
      t1ActionConn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
      t1ActionConn.outputStream.use { it.write("{\"action\":\"t1_add\",\"documentNumber\":\"26PL301010\"}".toByteArray(Charsets.UTF_8)) }
      org.junit.Assert.assertEquals(200, t1ActionConn.responseCode)
      t1ActionConn.disconnect()
      org.junit.Assert.assertEquals("t1_add", receivedT1Action)
    } finally {
      server.stop()
    }
  }

  @Test
  fun `verify Gate CFS and T1 elements in Web Admin panels`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val adminHtml = context.assets.open("admin_panel.html").bufferedReader().use { it.readText() }
    org.junit.Assert.assertTrue("admin_panel.html must have Gate tab", adminHtml.contains("data-tab=\"view-gate\""))
    org.junit.Assert.assertTrue("admin_panel.html must have T1 tab", adminHtml.contains("data-tab=\"view-t1\""))
    org.junit.Assert.assertTrue("admin_panel.html must have tab-view-gate", adminHtml.contains("id=\"tab-view-gate\""))
    org.junit.Assert.assertTrue("admin_panel.html must have tab-view-t1", adminHtml.contains("id=\"tab-view-t1\""))
    org.junit.Assert.assertTrue("admin_panel.html must have delivery modal", adminHtml.contains("gate-delivery-modal"))
    org.junit.Assert.assertTrue("admin_panel.html must have dispatch create modal", adminHtml.contains("gate-dispatch-create-modal"))
    org.junit.Assert.assertTrue("admin_panel.html must have unit modal", adminHtml.contains("gate-unit-modal"))

    val standalonePath = java.io.File("KapiKluska_Web_Admin_Standalone.html").let {
      if (it.exists()) it else java.io.File("app/KapiKluska_Web_Admin_Standalone.html")
    }
    if (standalonePath.exists()) {
      val standaloneHtml = standalonePath.readText()
      org.junit.Assert.assertTrue("Standalone must have Gate tab", standaloneHtml.contains("data-tab=\"view-gate\""))
      org.junit.Assert.assertTrue("Standalone must have T1 tab", standaloneHtml.contains("data-tab=\"view-t1\""))
      org.junit.Assert.assertTrue("Standalone must have LAN button", standaloneHtml.contains("lan-config-btn"))
      org.junit.Assert.assertTrue("Standalone must have Serwer LAN", standaloneHtml.contains("Serwer LAN (Live)"))
      org.junit.Assert.assertTrue("Standalone must preserve Firebase default DB", standaloneHtml.contains("kapi-kluska/(default)"))
      org.junit.Assert.assertTrue("Standalone must preserve Firebase separate label", standaloneHtml.contains("Firebase (oddzielna baza)"))
    }
  }
}
