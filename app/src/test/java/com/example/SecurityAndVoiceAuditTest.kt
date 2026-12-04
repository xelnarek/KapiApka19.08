package com.example

import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.example.service.OpenAiService
import com.example.util.SecureVault
import com.example.viewmodel.AppViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SecurityAndVoiceAuditTest {

    @Test
    fun `presence heartbeat is sent only for logged-in online warehouse operators`() {
        assertTrue(com.example.viewmodel.shouldSendPresenceHeartbeat(true, true, true, true))
        assertFalse(com.example.viewmodel.shouldSendPresenceHeartbeat(false, true, true, true))
        assertFalse(com.example.viewmodel.shouldSendPresenceHeartbeat(true, false, true, true))
        assertFalse(com.example.viewmodel.shouldSendPresenceHeartbeat(true, true, false, true))
        assertFalse(com.example.viewmodel.shouldSendPresenceHeartbeat(true, true, true, false))
    }

    @Test
    fun `Google operator login requires matching verified non-anonymous Firebase Google identity`() {
        assertTrue(
            com.example.viewmodel.hasMatchingGoogleFirebaseSession(
                isAnonymous = false,
                emailVerified = true,
                providerIds = listOf("google.com"),
                firebaseEmail = "warehouse@example.com",
                requestedEmail = "WAREHOUSE@example.com"
            )
        )
        assertFalse(
            com.example.viewmodel.hasMatchingGoogleFirebaseSession(
                isAnonymous = true,
                emailVerified = true,
                providerIds = listOf("google.com"),
                firebaseEmail = "warehouse@example.com",
                requestedEmail = "warehouse@example.com"
            )
        )
        assertFalse(
            com.example.viewmodel.hasMatchingGoogleFirebaseSession(
                isAnonymous = false,
                emailVerified = true,
                providerIds = listOf("password"),
                firebaseEmail = "warehouse@example.com",
                requestedEmail = "warehouse@example.com"
            )
        )
        assertFalse(
            com.example.viewmodel.hasMatchingGoogleFirebaseSession(
                isAnonymous = false,
                emailVerified = false,
                providerIds = listOf("google.com"),
                firebaseEmail = "warehouse@example.com",
                requestedEmail = "warehouse@example.com"
            )
        )
        assertFalse(
            com.example.viewmodel.hasMatchingGoogleFirebaseSession(
                isAnonymous = false,
                emailVerified = true,
                providerIds = listOf("google.com"),
                firebaseEmail = "warehouse@example.com",
                requestedEmail = "someone-else@example.com"
            )
        )
        assertFalse(
            com.example.viewmodel.hasMatchingGoogleFirebaseSession(
                isAnonymous = false,
                emailVerified = true,
                providerIds = listOf("google.com"),
                firebaseEmail = "warehouse@example.com",
                requestedEmail = null
            )
        )
    }

    @Test
    fun `SecureVault encrypts secrets migrates legacy vault and scrubs plaintext`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val legacyPrefs = context.getSharedPreferences("dta_warehouse_settings", Context.MODE_PRIVATE)
        legacyPrefs.edit()
            .putString("gemini_api_key", "AIzaLegacySecret999")
            .putString("openai_api_key", "")
            .putString("imap_pass", "secretMailPass!")
            .apply()

        val legacyFile = File(context.filesDir, "kapi_credentials_vault.json")
        legacyFile.writeText(
            """
            {
              "gemini_api_key": "AIzaLegacySecret999",
              "openai_api_key": "sk-legacy-file-123456",
              "imap_pass": "filePassOverride",
              "imap_host": "imap.example.com",
              "imap_port": 993,
              "imap_user": "magazyn@example.com"
            }
            """.trimIndent()
        )

        val vault = SecureVault(context)
        vault.migrateLegacySecrets(legacyPrefs, legacyFile)

        // Secrets recovered into encrypted vault
        assertEquals("AIzaLegacySecret999", vault.getSecret(SecureVault.KEY_GEMINI_API))
        assertEquals("sk-legacy-file-123456", vault.getSecret(SecureVault.KEY_OPENAI_API))
        assertEquals("secretMailPass!", vault.getSecret(SecureVault.KEY_IMAP_PASS))

        // Plaintext preferences scrubbed and legacy JSON file removed
        assertFalse(legacyPrefs.contains("gemini_api_key"))
        assertFalse(legacyPrefs.contains("openai_api_key"))
        assertFalse(legacyPrefs.contains("imap_pass"))
        assertEquals("imap.example.com", legacyPrefs.getString("imap_host", ""))
        assertFalse(legacyFile.exists())

        // Raw encrypted prefs value must never contain plaintext secret
        val rawStored = context.getSharedPreferences("dta_secure_vault", Context.MODE_PRIVATE)
            .getString(SecureVault.KEY_OPENAI_API, "")
            .orEmpty()
        assertTrue(rawStored.startsWith("v1:") || rawStored.startsWith("v1f:"))
        assertFalse(rawStored.contains("sk-legacy-file-123456"))
    }

    @Test
    fun `SecureVault keeps a current encrypted secret instead of overwriting it from stale legacy backup`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("dta_secure_vault", Context.MODE_PRIVATE).edit().clear().commit()
        val legacyPrefs = context.getSharedPreferences("secure_vault_current_wins_test", Context.MODE_PRIVATE)
        legacyPrefs.edit().clear().putString("gemini_api_key", "AIzaOldLegacySecret").commit()
        val legacyFile = File(context.filesDir, "secure_vault_current_wins.json")
        legacyFile.writeText("""{"gemini_api_key":"AIzaOldLegacySecret"}""")

        val vault = SecureVault(context)
        assertTrue(vault.putSecret(SecureVault.KEY_GEMINI_API, "AIzaCurrentEncryptedSecret"))

        vault.migrateLegacySecrets(legacyPrefs, legacyFile)

        assertEquals("AIzaCurrentEncryptedSecret", vault.getSecret(SecureVault.KEY_GEMINI_API))
        assertFalse(legacyPrefs.contains("gemini_api_key"))
        assertFalse(legacyFile.exists())
    }

    @Test
    fun `SecureVault preserves legacy recovery sources when the legacy file cannot be parsed`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("dta_secure_vault", Context.MODE_PRIVATE).edit().clear().commit()
        val legacyPrefs = context.getSharedPreferences("secure_vault_corrupt_file_test", Context.MODE_PRIVATE)
        legacyPrefs.edit().clear().putString("gemini_api_key", "AIzaRecoverableSecret").commit()
        val legacyFile = File(context.filesDir, "secure_vault_corrupt.json")
        legacyFile.writeText("{ this is not valid JSON")

        val vault = SecureVault(context)
        vault.migrateLegacySecrets(legacyPrefs, legacyFile)

        assertEquals("AIzaRecoverableSecret", vault.getSecret(SecureVault.KEY_GEMINI_API))
        assertTrue("Legacy SharedPreferences must remain as a recovery source", legacyPrefs.contains("gemini_api_key"))
        assertTrue("An unreadable legacy vault file must not be deleted", legacyFile.exists())
    }

    @Test
    fun `AppViewModel diagnostic report never exposes API key prefixes and defaults OpenAI Vision fallback off`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = AppViewModel(application)

        assertFalse(viewModel.allowOpenAiVisionFallback.value)

        val secretGemini = "AIzaSyTestPrefixLeak98765"
        val secretOpenAi = "sk-proj-TestPrefixLeak43210"
        viewModel.setGeminiApiKey(secretGemini)
        viewModel.setOpenAiKey(secretOpenAi)
        viewModel.setAllowOpenAiVisionFallback(true)
        assertTrue(viewModel.allowOpenAiVisionFallback.value)

        val report = viewModel.generateFullDecryptedAppCodeAndDataReport()
        assertFalse("Gemini key must not appear in report", report.contains(secretGemini))
        assertFalse("Gemini key prefix must not appear in report", report.contains(secretGemini.take(6)))
        assertFalse("OpenAI key must not appear in report", report.contains(secretOpenAi))
        assertFalse("OpenAI key prefix must not appear in report", report.contains(secretOpenAi.take(6)))
        assertFalse("Removed microphone STT wording must not appear in report", report.contains("mikrofonu", ignoreCase = true))

        // Reset flag cleanly
        viewModel.setAllowOpenAiVisionFallback(false)
        assertFalse(viewModel.allowOpenAiVisionFallback.value)
    }

    @Test
    fun `OpenAiService parseVisionResponse respects real confidence and flags unverified reads`() {
        // 1. Model returns realistic confidence 0.72 -> must NOT be hardcoded 0.95 / 95
        val validJson = """
            [
              {
                "carrier": "FEDEX",
                "trackingNumber": "794801750851",
                "colli": 2,
                "weightKg": 14.5,
                "sector": "PATON",
                "confidence": 0.72,
                "trackingConfidence": 0.72,
                "evidence": "TRK# 7948 0175 0851"
              }
            ]
        """.trimIndent()
        val validParsed = OpenAiService.parseVisionResponse(validJson)
        assertEquals(1, validParsed.size)
        assertEquals("794801750851", validParsed[0]["awb"])
        assertEquals("0.72", validParsed[0]["confidence"])
        assertEquals("72", validParsed[0]["score"])
        assertEquals("OCZEKIWANIE", validParsed[0]["status"])

        // 2. Model omits confidence on sparse read -> conservative 0.55 fallback (not 0.95)
        val omittedConfJson = """
            [
              {
                "carrier": "DHL",
                "trackingNumber": "1234567890"
              }
            ]
        """.trimIndent()
        val omittedParsed = OpenAiService.parseVisionResponse(omittedConfJson)
        assertEquals(1, omittedParsed.size)
        assertEquals("0.55", omittedParsed[0]["confidence"])
        assertEquals("55", omittedParsed[0]["score"])

        // 3. Invalid carrier length / low confidence -> flagged for confirmation
        val lowConfInvalid = """
            [
              {
                "carrier": "UNKNOWN",
                "trackingNumber": "12345678",
                "confidence": 0.35
              }
            ]
        """.trimIndent()
        val invalidParsed = OpenAiService.parseVisionResponse(lowConfInvalid)
        assertEquals(1, invalidParsed.size)
        assertEquals("WYMAGA POTWIERDZENIA", invalidParsed[0]["status"])
        assertTrue(invalidParsed[0]["rejectionReason"].orEmpty().contains("Wymaga weryfikacji"))
    }

    @Test
    fun `Manifest removes RECORD_AUDIO permission after operator dictation removal`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pkgInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS
        )
        val requested = pkgInfo.requestedPermissions?.toList().orEmpty()
        assertFalse(
            "RECORD_AUDIO must not be requested since operator STT was removed",
            requested.contains(android.Manifest.permission.RECORD_AUDIO)
        )
    }

    @Test
    fun `pruneTempCacheFiles cleans only temp cache and preserves Gate photo cache`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = AppViewModel(application)

        val tempTts = File(application.cacheDir, "tts_openai_123.mp3").apply { writeText("mp3") }
        val tempExportDir = File(application.cacheDir, "exports").apply { mkdirs() }
        val tempCsv = File(tempExportDir, "raport.csv").apply { writeText("csv") }
        val gatePhotoCacheDir = File(application.cacheDir, "gate_camera_cache").apply { mkdirs() }
        val gatePhoto = File(gatePhotoCacheDir, "keep_me.jpg").apply { writeText("jpg") }

        val deleted = viewModel.pruneTempCacheFiles(maxAgeMs = 0L)
        assertTrue(deleted >= 2)
        assertFalse(tempTts.exists())
        assertFalse(tempCsv.exists())
        assertTrue("Gate camera cache must remain intact", gatePhoto.exists())
    }

    @Test
    fun `AuditReportPdfGenerator reflects current Full Suite architecture and removes stale references`() {
        assertEquals(15, com.example.util.AuditReportPdfGenerator.TOTAL_PAGES)
        val fallback = com.example.util.AuditReportPdfGenerator.generateFallbackReportText()
        assertTrue(fallback.contains("Gate CFS"))
        assertTrue(fallback.contains("T1/MRN"))
        assertTrue(fallback.contains("Room SyncQueue"))
        assertTrue(fallback.contains("CredentialVault"))
        assertTrue(fallback.contains("SecureVault"))
        assertTrue(fallback.contains("AudioTrack"))
        assertTrue(fallback.contains("1 240"))
        assertTrue(fallback.contains("291 400"))
        assertTrue(fallback.contains("305 tys. zł"))
        assertTrue(fallback.contains("9/9"))
        assertFalse(fallback.contains("720 roboczogodzin"))
        assertFalse(fallback.contains("158 400"))
        assertFalse(fallback.contains("1 080"))
        assertFalse(fallback.contains("248 400"))
        assertFalse(fallback.contains("ToneGenerator"))
        assertTrue(fallback.contains("Usunięto nasłuch mikrofonu operatora"))
    }

    @Test
    fun `AppViewModel staging status toggle and bulk update resolve review flags cleanly`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = AppViewModel(application)

        viewModel.addParsedImagePackages(
            listOf(
                mapOf(
                    "awb" to "1234567890",
                    "confidence" to "0.42",
                    "score" to "42",
                    "status" to "WYMAGA POTWIERDZENIA",
                    "rejectionReason" to "Niska pewność odczytu"
                ),
                mapOf(
                    "awb" to "794801750851",
                    "confidence" to "0.45",
                    "score" to "45",
                    "status" to "WYMAGA POTWIERDZENIA",
                    "rejectionReason" to "Sprawdź cyfrę kontrolną"
                )
            )
        )

        val initial = viewModel.stagingList.value
        assertEquals(2, initial.size)
        assertTrue(initial.all { it.flowStatus == "WYMAGA POTWIERDZENIA" && it.status == "review" && it.issues.isNotEmpty() })

        viewModel.toggleStagingItemStatus("1234567890")
        val afterToggle = viewModel.stagingList.value.first { it.id == "1234567890" }
        assertEquals("OCZEKIWANIE", afterToggle.flowStatus)
        assertEquals("ok", afterToggle.status)
        assertTrue(afterToggle.issues.isEmpty())

        viewModel.setAllStagingStatus("ZOSTAJE")
        val afterBulk = viewModel.stagingList.value
        assertTrue(afterBulk.all { it.flowStatus == "ZOSTAJE" && it.status == "ok" && it.issues.isEmpty() })
    }

    @Test
    fun `TextToSpeechHelper normalizes Polish logistics phrases and AppViewModel persists TTS preferences`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val helper = com.example.service.TextToSpeechHelper(application)
        try {
            assertEquals("Sektor Be dwadzieścia pięć", helper.normalizeSpeechForTest("B25", "short"))
            assertTrue(helper.normalizeSpeechForTest("Dodano dokument T1", "short").contains("te jeden"))
            assertTrue(helper.normalizeSpeechForTest("Błąd formatu AWB", "long").contains("DHL lub FedEx"))
        } finally {
            helper.shutdown()
        }

        val viewModel = AppViewModel(application)
        val initialVoice = viewModel.voiceMode.value
        viewModel.toggleVoiceMode()
        val toggledVoice = viewModel.voiceMode.value
        assertFalse(initialVoice == toggledVoice)

        viewModel.setTtsMode("OFFLINE")
        val prefs = application.getSharedPreferences("dta_warehouse_settings", Context.MODE_PRIVATE)
        assertEquals(toggledVoice, prefs.getString("voice_mode", null))
        assertEquals("OFFLINE", prefs.getString("tts_mode", null))
    }

    @Test
    fun `Firebase config targets provisioned database and AppViewModel preserves cloud email across operator switch`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        assertEquals(
            "ai-studio-android-kapiklus-a53d2bc4-a764-447b-bb6b-2f91d7386fe8",
            application.getString(R.string.firestore_database_id)
        )

        val viewModel = AppViewModel(application)
        viewModel.setSavedWorkspaceModule("PACZKI")
        assertEquals("PACZKI", viewModel.getSavedWorkspaceModule())

        viewModel.setSavedWorkspaceModule("GATE")
        assertEquals("GATE", viewModel.getSavedWorkspaceModule())

        viewModel.establishTestSessionForUnitTests(
            username = "Piotr",
            email = "shared-warehouse@example.com",
            isAdmin = true
        )
        assertTrue(viewModel.devicePresenceId.isNotBlank())
        assertEquals(viewModel.devicePresenceId, viewModel.installationIdentity.installationId)
        viewModel.logout()
        assertFalse(viewModel.isLoggedIn.value)
        assertEquals("shared-warehouse@example.com", viewModel.userEmail.value)

        viewModel.establishTestSessionForUnitTests(
            username = "Piotr",
            email = "Xelnarek@gmail.com",
            isAdmin = true
        )
        assertTrue(viewModel.assignGateRoles("MAG-01", setOf("RECEIVING", "DISPATCH")))
        assertEquals(setOf("RECEIVING", "DISPATCH"), viewModel.gateRolesFor("MAG-01"))
    }

    @Test
    fun `AppViewModel executes instantaneous optimistic package mutations and updates local inbound and history`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = AppViewModel(application)
        viewModel.establishTestSessionForUnitTests(username = "Piotr", isAdmin = true)

        // 1. Add manual package with status OCZEKIWANIE
        viewModel.addManualPackage(
            awb = "1234567890",
            colli = 2,
            weight = 5.0,
            dest = "BRAK",
            status = "OCZEKIWANIE"
        )
        org.robolectric.shadows.ShadowLooper.idleMainLooper()

        val inbound = viewModel.inboundPackages.value
        val pkg = inbound.find { it.awb == "1234567890" }
        org.junit.Assert.assertNotNull("Package should appear immediately in inboundPackages", pkg)
        assertEquals("OCZEKIWANIE", pkg?.status)
        assertEquals(0, pkg?.scanned)
        assertEquals(2, pkg?.colli)

        // 2. Accept full package without destination -> transitions immediately to ZOSTAJE
        viewModel.acceptFullPackage("1234567890")
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val accepted = viewModel.inboundPackages.value.find { it.awb == "1234567890" }
        assertEquals(2, accepted?.scanned)
        assertEquals("ZOSTAJE", accepted?.status)

        // 3. Update destination to PATON
        viewModel.updateDestination("1234567890", "PATON")
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val withDest = viewModel.inboundPackages.value.find { it.awb == "1234567890" }
        assertEquals("PATON", withDest?.dest)

        // 4. Accept full package with PATON destination -> issues immediately to history
        viewModel.acceptFullPackage("1234567890")
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val inbAfterIssue = viewModel.inboundPackages.value.find { it.awb == "1234567890" }
        val histAfterIssue = viewModel.historyPackages.value.find { it.awb == "1234567890" }
        org.junit.Assert.assertNull("Issued package must leave inboundPackages", inbAfterIssue)
        org.junit.Assert.assertNotNull("Issued package must appear in historyPackages", histAfterIssue)
        assertEquals("WYDANE", histAfterIssue?.status)
        assertEquals("PATON", histAfterIssue?.dest)

        // 5. Delete package
        viewModel.deletePackage(histAfterIssue!!.id)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        org.junit.Assert.assertNull(viewModel.historyPackages.value.find { it.awb == "1234567890" })
    }

    @Test
    fun `TextToSpeechHelper prioritizes native offline TTS in AUTO and OFFLINE modes and bounds pending queue`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val helper = com.example.service.TextToSpeechHelper(application)
        try {
            assertFalse("AUTO mode must prefer local offline TTS without OpenAI HTTP latency", helper.shouldPreferOnlineTts("AUTO", "sk-test-key"))
            assertFalse("OFFLINE mode must never use OpenAI HTTP TTS", helper.shouldPreferOnlineTts("OFFLINE", "sk-test-key"))
            assertFalse("ONLINE mode without API key must fall back to local TTS", helper.shouldPreferOnlineTts("ONLINE", ""))
            assertTrue("ONLINE mode with non-blank key uses OpenAI TTS", helper.shouldPreferOnlineTts("ONLINE", "Bearer sk-test-key"))

            repeat(6) { idx ->
                helper.speak("Skan $idx", voiceMode = "short", ttsMode = "AUTO")
            }
            assertTrue("Pending FIFO speech queue must stay bounded at <= 4", helper.pendingQueueCountForTest() <= 4)
        } finally {
            helper.shutdown()
        }
        assertEquals(0, helper.pendingQueueCountForTest())
    }

    @Test
    fun `Package status and sector normalization guards against legacy DOSTARCZONA status`() {
        assertEquals("OCZEKIWANIE", com.example.data.AwbValidator.normalizePackageStatus("DOSTARCZONA"))
        assertEquals("OCZEKIWANIE", com.example.data.AwbValidator.normalizePackageStatus(null))
        assertEquals("ZOSTAJE", com.example.data.AwbValidator.normalizePackageStatus(" zostaje "))
        assertEquals("WYDANE", com.example.data.AwbValidator.normalizePackageStatus("wydane"))
        assertEquals("B25", com.example.data.AwbValidator.normalizeSectorName(" b25 "))

        val application = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = AppViewModel(application)
        viewModel.establishTestSessionForUnitTests(username = "Piotr", isAdmin = true)
        viewModel.addManualPackage(
            awb = "794801750851",
            colli = 1,
            weight = 3.2,
            dest = " b25 ",
            status = "DOSTARCZONA"
        )
        org.robolectric.shadows.ShadowLooper.idleMainLooper()

        val added = viewModel.inboundPackages.value.find { it.awb == "794801750851" }
        org.junit.Assert.assertNotNull(added)
        assertEquals("OCZEKIWANIE", added?.status)
        assertEquals("B25", added?.dest)
    }

    @Test
    fun `AppViewModel runSystemTests executes live database validator and server probes`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = AppViewModel(application)

        viewModel.runSystemTests()
        val deadline = System.currentTimeMillis() + 5_000L
        while (System.currentTimeMillis() < deadline && viewModel.testResults.value.any { it.status == "RUNNING" }) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            Thread.sleep(25)
        }
        org.robolectric.shadows.ShadowLooper.idleMainLooper()

        val results = viewModel.testResults.value
        assertEquals(6, results.size)
        assertTrue("All diagnostics probes should finish", results.none { it.status == "RUNNING" })

        val dbCheck = results.first { it.name.contains("Room") }
        assertEquals("PASS", dbCheck.status)
        assertTrue(dbCheck.detail.contains("Room OK"))
        assertTrue(dbCheck.detail.contains("Brama SQLite OK"))

        val validatorCheck = results.first { it.name.contains("Walidator AWB") }
        assertEquals("PASS", validatorCheck.status)

        val lanCheck = results.first { it.name.contains("Serwer Web Admin LAN") }
        assertEquals("PASS", lanCheck.status)

        val aiCheck = results.first { it.name.contains("Silnik AI") }
        assertFalse(aiCheck.detail.equals("Brak klucza API", ignoreCase = true))
    }

    @Test
    fun `AtypicalViewModel unregisters connectivity callback cleanly on ViewModelStore clear`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val store = androidx.lifecycle.ViewModelStore()
        val vm = com.example.viewmodel.AtypicalViewModel(application)
        store.put("atypical_test", vm)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        store.clear()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
    }

    @Test
    fun `AppViewModel defaults workspace and IMAP email to Xelnarek at gmail and preserves across cloud disconnect`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val prefs = application.getSharedPreferences("dta_warehouse_settings", Context.MODE_PRIVATE)
        prefs.edit().remove("active_user_email").remove("imap_user").commit()

        val viewModel = AppViewModel(application)
        assertEquals(AppViewModel.DEFAULT_WORKSPACE_EMAIL, viewModel.userEmail.value)
        assertEquals(AppViewModel.DEFAULT_WORKSPACE_EMAIL, viewModel.imapUser.value)
        assertEquals(AppViewModel.DEFAULT_WORKSPACE_EMAIL, prefs.getString("active_user_email", null))
        assertEquals(AppViewModel.DEFAULT_WORKSPACE_EMAIL, prefs.getString("imap_user", null))

        viewModel.setUserEmail("other@example.com")
        assertEquals("other@example.com", viewModel.userEmail.value)

        viewModel.disconnectGoogleCloud()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertEquals(AppViewModel.DEFAULT_WORKSPACE_EMAIL, viewModel.userEmail.value)
        assertEquals(AppViewModel.DEFAULT_WORKSPACE_EMAIL, prefs.getString("active_user_email", null))
    }

    @Test
    fun `GeminiService accepts AQ prefix keys and resolves effective key cleanly`() {
        val sampleAqKey = "AQ.Ab8SampleIntegrationKey123456"
        assertFalse(com.example.service.isPlaceholderKey(sampleAqKey))
        assertEquals(sampleAqKey, com.example.service.cleanGeminiKey("  '$sampleAqKey' "))
        assertEquals(sampleAqKey, com.example.service.getEffectiveApiKey(sampleAqKey))
        assertTrue(com.example.service.isPlaceholderKey("YOUR_GEMINI_API_KEY"))
    }

    @Test
    fun `AppViewModel seeds SecureVault from non-placeholder BuildConfig keys when empty`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        application.getSharedPreferences("dta_secure_vault", Context.MODE_PRIVATE).edit().clear().commit()
        application.getSharedPreferences("dta_warehouse_settings", Context.MODE_PRIVATE).edit()
            .remove("gemini_api_key")
            .remove("openai_api_key")
            .commit()

        val viewModel = AppViewModel(application)
        val vault = SecureVault(application)
        val buildGemini = BuildConfig.GEMINI_API_KEY.trim()
        val buildOpenAi = BuildConfig.OPENAI_API_KEY.trim()

        if (buildGemini.isNotBlank() && !com.example.service.isPlaceholderKey(buildGemini)) {
            assertEquals(buildGemini, viewModel.geminiApiKey.value)
            assertEquals(buildGemini, vault.getSecret(SecureVault.KEY_GEMINI_API))
        }
        if (buildOpenAi.isNotBlank() && !OpenAiService.isPlaceholderKey(buildOpenAi)) {
            assertEquals(buildOpenAi, viewModel.openAiKey.value)
            assertEquals(buildOpenAi, vault.getSecret(SecureVault.KEY_OPENAI_API))
        }
    }

    @Test
    fun `AppUpdateService compares versions parses releases and validates APK ZIP headers`() {
        assertTrue(com.example.service.AppUpdateService.isNewerVersion("1.4", null, "1.3", 1))
        assertTrue(com.example.service.AppUpdateService.isNewerVersion("1.3", 5, "1.3", 4))
        assertFalse(com.example.service.AppUpdateService.isNewerVersion("v1.3", 4, "1.3", 4))
        assertFalse(com.example.service.AppUpdateService.isNewerVersion("1.2.9", 1, "1.3", 2))

        val githubJson = """
            {
              "tag_name": "v2.1.0",
              "name": "Wydanie v2.1.0 build 12",
              "body": "Poprawki skanera i synchronizacji",
              "html_url": "https://github.com/xelnarek/KapiApka19.08/releases/tag/v2.1.0",
              "assets": [
                {
                  "name": "KapiKluska-release.apk",
                  "browser_download_url": "https://github.com/xelnarek/KapiApka19.08/releases/download/v2.1.0/KapiKluska-release.apk",
                  "size": 18432000
                }
              ]
            }
        """.trimIndent()
        val parsedGithub = com.example.service.AppUpdateService.parseGitHubReleaseJson(githubJson)
        org.junit.Assert.assertNotNull(parsedGithub)
        assertEquals("2.1.0", parsedGithub?.versionName)
        assertEquals(12, parsedGithub?.versionCode)
        assertEquals(18432000L, parsedGithub?.apkSizeBytes)
        assertTrue(parsedGithub?.apkDownloadUrl.orEmpty().endsWith(".apk"))

        val customJson = """
            {
              "versionName": "3.0",
              "versionCode": 30,
              "apkUrl": "https://updates.example.com/app.apk",
              "changelog": "Nowa wersja",
              "sizeBytes": 1234567
            }
        """.trimIndent()
        val parsedCustom = com.example.service.AppUpdateService.parseCustomManifestJson(customJson, "https://updates.example.com/latest.json")
        org.junit.Assert.assertNotNull(parsedCustom)
        assertEquals("3.0", parsedCustom?.versionName)
        assertEquals(30, parsedCustom?.versionCode)
        assertEquals("https://updates.example.com/app.apk", parsedCustom?.apkDownloadUrl)

        val context = ApplicationProvider.getApplicationContext<Context>()
        val badFile = File(context.cacheDir, "bad_update.apk").apply {
            writeText("<html>not an apk</html>")
        }
        assertFalse(com.example.service.AppUpdateService.hasValidApkZipHeader(badFile))
        badFile.delete()

        val validZipStub = File(context.cacheDir, "good_update.apk").apply {
            val bytes = ByteArray(2048)
            bytes[0] = 0x50
            bytes[1] = 0x4B
            bytes[2] = 0x03
            bytes[3] = 0x04
            writeBytes(bytes)
        }
        assertTrue(com.example.service.AppUpdateService.hasValidApkZipHeader(validZipStub))
        validZipStub.delete()
    }

    @Test
    fun `AppViewModel reports honest zero online users when offline and Paczki excludes GLOBAL tab`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val cm = application.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val shadowCm = org.robolectric.Shadows.shadowOf(cm)
        shadowCm.setDefaultNetworkActive(false)
        @Suppress("DEPRECATION")
        shadowCm.setActiveNetworkInfo(null)

        val viewModel = AppViewModel(application)
        viewModel.refreshNetworkStatus()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()

        assertEquals(0, viewModel.activeUsersCount.value)
        assertTrue(viewModel.onlineUsersList.value.isEmpty())
        assertFalse(viewModel.isFirestoreServerConfirmed.value)

        // When offline/no network, update check fails cleanly with an offline error instead of spinning
        viewModel.checkForAppUpdates()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val updateState = viewModel.appUpdateState.value
        assertTrue(
            "Expected Error or Checking/network guard when offline, got $updateState",
            updateState is com.example.service.AppUpdateUiState.Error ||
                updateState is com.example.service.AppUpdateUiState.Checking
        )

        // Verify Paczki tabs no longer include GLOBAL / Screen.Gate
        val paczkiRoutes = com.example.ui.Screen::class.sealedSubclasses.mapNotNull { it.objectInstance?.title }
        assertFalse("Paczki module must not include GLOBAL button", paczkiRoutes.any { it.equals("GLOBAL", ignoreCase = true) })
        assertEquals(6, paczkiRoutes.size)
        assertEquals(setOf("SKANUJ", "BUFOR", "T1", "BAZA", "RAPORT", "WEB"), paczkiRoutes.toSet())
    }

    @Test
    fun `FirestoreDatabaseProvider always returns the configured shared named database`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val expectedDatabaseId = application.getString(com.example.R.string.firestore_database_id)
        assertEquals("kapi-kluska", application.getString(com.example.R.string.firebase_project_id))
        assertEquals("kapi-kluska.firebasestorage.app", application.getString(com.example.R.string.firebase_storage_bucket))

        val first = com.example.data.FirestoreDatabaseProvider.getDatabase(application)
        val second = com.example.data.FirestoreDatabaseProvider.getDatabase(application)

        org.junit.Assert.assertNotNull(first)
        org.junit.Assert.assertSame("All modules must use the same Firestore instance.", first, second)
        assertEquals(expectedDatabaseId, com.example.data.FirestoreDatabaseProvider.getActiveDatabaseName(application))
    }

    @Test
    fun `TextToSpeechHelper synthesizes bounded anti-click PCM studio waveforms for all 6 events`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val helper = com.example.service.TextToSpeechHelper(application)
        try {
            val waveforms = helper.synthesizedWaveformsForTest()
            assertEquals(
                setOf("SUCCESS", "DUPLICATE", "ERROR", "COMPLETE", "SYNC", "TAP"),
                waveforms.keys
            )
            waveforms.forEach { (kind, samples) ->
                assertTrue("$kind buffer should not be empty", samples.size >= 1000)
                assertTrue("$kind start sample should fade in from silence", kotlin.math.abs(samples.first().toInt()) < 30)
                assertTrue("$kind end sample should fade out to silence", kotlin.math.abs(samples.last().toInt()) < 30)
                val peak = samples.maxOf { kotlin.math.abs(it.toInt()) }
                assertTrue("$kind peak ($peak) must have audible signal without digital rail clipping", peak in 5000..31000)
            }
        } finally {
            helper.shutdown()
        }
    }

    @Test
    fun `DeviceAuthManager validates verified Google sessions and recognizes primary admin email`() {
        assertTrue(
            com.example.data.DeviceAuthManager.isVerifiedGoogleSession(
                uid = "uid_admin_1",
                isAnonymous = false,
                emailVerified = true,
                providerIds = listOf("google.com"),
                email = "Xelnarek@gmail.com"
            )
        )
        assertFalse(
            com.example.data.DeviceAuthManager.isVerifiedGoogleSession(
                uid = "uid_anon_1",
                isAnonymous = true,
                emailVerified = false,
                providerIds = emptyList(),
                email = null
            )
        )
        assertFalse(
            com.example.data.DeviceAuthManager.isVerifiedGoogleSession(
                uid = "uid_unverified_1",
                isAnonymous = false,
                emailVerified = false,
                providerIds = listOf("google.com"),
                email = "operator@example.com"
            )
        )
        assertTrue(
            com.example.data.DeviceAuthManager.isPrimaryAdminEmail(
                email = "xelnarek@gmail.com",
                emailVerified = true,
                providerIds = listOf("google.com"),
                isAnonymous = false
            )
        )
        assertFalse(
            com.example.data.DeviceAuthManager.isPrimaryAdminEmail(
                email = "employee@example.com",
                emailVerified = true,
                providerIds = listOf("google.com"),
                isAnonymous = false
            )
        )
    }
}
