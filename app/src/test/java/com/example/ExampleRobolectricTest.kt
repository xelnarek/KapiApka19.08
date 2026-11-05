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
}
