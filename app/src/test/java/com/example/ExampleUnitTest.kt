package com.example

import com.example.data.AwbValidator
import org.junit.Assert.*
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun testWeightExtraction() {
        assertEquals(14.5, AwbValidator.extractWeightFromText("Weight: 14.50 kg") ?: 0.0, 0.001)
        assertEquals(14.5, AwbValidator.extractWeightFromText("Weight - 14.5") ?: 0.0, 0.001)
        assertEquals(12.5, AwbValidator.extractWeightFromText("Waga: 12,5 kg") ?: 0.0, 0.001)
        assertEquals(8.5, AwbValidator.extractWeightFromText("ACT WGT: 8.5 KG") ?: 0.0, 0.001)
        assertEquals(8.5, AwbValidator.extractWeightFromText("ACT. WGT: 8.5 KG") ?: 0.0, 0.001)
        assertEquals(12.0, AwbValidator.extractWeightFromText("Gross Weight: 12 KG") ?: 0.0, 0.001)
        assertEquals(22.0, AwbValidator.extractWeightFromText("Total Weight: 22.0") ?: 0.0, 0.001)
        assertEquals(8.5, AwbValidator.extractWeightFromText("KG - 8.5") ?: 0.0, 0.001)
        assertNull(AwbValidator.extractWeightFromText("JD014600010992345678 PATON"))
    }

    @Test
    fun testColliExtraction() {
        assertEquals(3, AwbValidator.extractColliFromText("Colli: 3"))
        assertEquals(3, AwbValidator.extractColliFromText("Colli 3"))
        assertEquals(3, AwbValidator.extractColliFromText("Colli=3"))
        assertEquals(3, AwbValidator.extractColliFromText("Colli - 3"))
        assertEquals(4, AwbValidator.extractColliFromText("Pcs: 4"))
        assertEquals(2, AwbValidator.extractColliFromText("Piece: 2"))
        assertEquals(4, AwbValidator.extractColliFromText("Pieces: 4"))
        assertEquals(3, AwbValidator.extractColliFromText("Total pieces: 3"))
        assertEquals(3, AwbValidator.extractColliFromText("Piece: 1/3"))
        assertEquals(4, AwbValidator.extractColliFromText("Pieces 1 OF 4"))
        assertEquals(3, AwbValidator.extractColliFromText("Piece: 2/3"))
        assertEquals(5, AwbValidator.extractColliFromText("Pcs: 2 z 5"))
        assertEquals(3, AwbValidator.extractColliFromText("PKG 1 OF 3"))
        assertEquals(3, AwbValidator.extractColliFromText("Piece 1 OF 3"))
        assertNull(AwbValidator.extractColliFromText("JD014600010992345678 B25"))
    }

    @Test
    fun testPackageParsingWithNullDefaults() {
        val rawAwb = "JD014600010992345678"
        val parsedNoMetadata = AwbValidator.extractPackageEntriesFromText(rawAwb)
        assertEquals(1, parsedNoMetadata.size)
        assertEquals(AwbValidator.cleanAwb(rawAwb), parsedNoMetadata[0].awb)
        assertEquals(1, parsedNoMetadata[0].colli) // Minimal colli defaults to obligatory 1
        assertNull(parsedNoMetadata[0].weight)

        val fullLabelText = """
            DHL EXPRESS
            WAYBILL: 1234567890
            Piece: 2/3
            Weight: 14.50 kg
            Destination: PATON
        """.trimIndent()

        val parsedFull = AwbValidator.extractSmartPackageEntriesFromText(fullLabelText, emptyList())
        assertEquals(1, parsedFull.size)
        assertEquals("1234567890", parsedFull[0].awb)
        assertEquals(3, parsedFull[0].colli)
        assertEquals(14.5, parsedFull[0].weight ?: 0.0, 0.001)
        assertEquals("PATON", parsedFull[0].dest)
    }

    @Test
    fun testUserSpecifiedSeparatorsForPackagesAndSectors() {
        // 1. 111111111111 1 20 (space)
        val p1 = AwbValidator.parseSingleStructuredLine("111111111111 1 20")
        assertNotNull(p1)
        assertEquals("111111111111", p1?.awb)
        assertEquals(1, p1?.colli)
        assertEquals(20.0, p1?.weight ?: 0.0, 0.001)

        // 2. 111111111111,1,30 (comma)
        val p2 = AwbValidator.parseSingleStructuredLine("111111111111,1,30")
        assertNotNull(p2)
        assertEquals("111111111111", p2?.awb)
        assertEquals(1, p2?.colli)
        assertEquals(30.0, p2?.weight ?: 0.0, 0.001)

        // 3. 111111111111;1;10 (semicolon)
        val p3 = AwbValidator.parseSingleStructuredLine("111111111111;1;10")
        assertNotNull(p3)
        assertEquals("111111111111", p3?.awb)
        assertEquals(1, p3?.colli)
        assertEquals(10.0, p3?.weight ?: 0.0, 0.001)

        // 4. 111111111111,1,10 (comma)
        val p4 = AwbValidator.parseSingleStructuredLine("111111111111,1,10")
        assertNotNull(p4)
        assertEquals("111111111111", p4?.awb)
        assertEquals(1, p4?.colli)
        assertEquals(10.0, p4?.weight ?: 0.0, 0.001)

        // 5. 111111111111;2 (colli only, no weight)
        val p5 = AwbValidator.parseSingleStructuredLine("111111111111;2")
        assertNotNull(p5)
        assertEquals("111111111111", p5?.awb)
        assertEquals(2, p5?.colli)
        assertNull(p5?.weight)

        // 6. 111111111111,2
        val p6 = AwbValidator.parseSingleStructuredLine("111111111111,2")
        assertNotNull(p6)
        assertEquals("111111111111", p6?.awb)
        assertEquals(2, p6?.colli)
        assertNull(p6?.weight)

        // 7. 111111111111 2
        val p7 = AwbValidator.parseSingleStructuredLine("111111111111 2")
        assertNotNull(p7)
        assertEquals("111111111111", p7?.awb)
        assertEquals(2, p7?.colli)
        assertNull(p7?.weight)

        // 8. 111111111111|1|10 (pipe)
        val p8 = AwbValidator.parseSingleStructuredLine("111111111111|1|10")
        assertNotNull(p8)
        assertEquals("111111111111", p8?.awb)
        assertEquals(1, p8?.colli)
        assertEquals(10.0, p8?.weight ?: 0.0, 0.001)

        // 9. 111111111111|2 (pipe colli)
        val p9 = AwbValidator.parseSingleStructuredLine("111111111111|2")
        assertNotNull(p9)
        assertEquals("111111111111", p9?.awb)
        assertEquals(2, p9?.colli)
        assertNull(p9?.weight)

        // 10. 111111111111 (raw AWB -> colli minimum 1, weight null)
        val p10 = AwbValidator.parseSingleStructuredLine("111111111111")
        assertNotNull(p10)
        assertEquals("111111111111", p10?.awb)
        assertEquals(1, p10?.colli)
        assertNull(p10?.weight)

        // 11. Sectors: 111111111111 WC
        val s1 = AwbValidator.parseSingleStructuredLine("111111111111 WC")
        assertNotNull(s1)
        assertEquals("111111111111", s1?.awb)
        assertEquals("WC", s1?.dest)
        assertEquals(1, s1?.colli)
        assertNull(s1?.weight)

        // 12. Sectors: 111111111111,WC
        val s2 = AwbValidator.parseSingleStructuredLine("111111111111,WC")
        assertNotNull(s2)
        assertEquals("111111111111", s2?.awb)
        assertEquals("WC", s2?.dest)

        // 13. Sectors: 111111111111;WC
        val s3 = AwbValidator.parseSingleStructuredLine("111111111111;WC")
        assertNotNull(s3)
        assertEquals("111111111111", s3?.awb)
        assertEquals("WC", s3?.dest)

        // 14. Sectors: 111111111111|WC
        val s4 = AwbValidator.parseSingleStructuredLine("111111111111|WC")
        assertNotNull(s4)
        assertEquals("111111111111", s4?.awb)
        assertEquals("WC", s4?.dest)

        // 15. Other Sectors: PATON, B25, B10
        val s5 = AwbValidator.parseSingleStructuredLine("111111111111;PATON")
        assertNotNull(s5)
        assertEquals("PATON", s5?.dest)

        val s6 = AwbValidator.parseSingleStructuredLine("111111111111,B25")
        assertNotNull(s6)
        assertEquals("B25", s6?.dest)

        val s7 = AwbValidator.parseSingleStructuredLine("111111111111|B10")
        assertNotNull(s7)
        assertEquals("B10", s7?.dest)
    }

    @Test
    fun testMultiLineBulkImportText() {
        val multiLineText = """
            111111111111 1 20
            222222222222,1,30
            333333333333;1;10
            444444444444|1|10
            555555555555;2
            666666666666 WC
            777777777777,PATON
            888888888888;B25;1;15
        """.trimIndent()

        val list = AwbValidator.extractPackageEntriesFromText(multiLineText)
        assertEquals(8, list.size)

        assertEquals("111111111111", list[0].awb)
        assertEquals(1, list[0].colli)
        assertEquals(20.0, list[0].weight ?: 0.0, 0.001)

        assertEquals("222222222222", list[1].awb)
        assertEquals(1, list[1].colli)
        assertEquals(30.0, list[1].weight ?: 0.0, 0.001)

        assertEquals("333333333333", list[2].awb)
        assertEquals(1, list[2].colli)
        assertEquals(10.0, list[2].weight ?: 0.0, 0.001)

        assertEquals("444444444444", list[3].awb)
        assertEquals(1, list[3].colli)
        assertEquals(10.0, list[3].weight ?: 0.0, 0.001)

        assertEquals("555555555555", list[4].awb)
        assertEquals(2, list[4].colli)
        assertNull(list[4].weight)

        assertEquals("666666666666", list[5].awb)
        assertEquals("WC", list[5].dest)

        assertEquals("777777777777", list[6].awb)
        assertEquals("PATON", list[6].dest)

        assertEquals("888888888888", list[7].awb)
        assertEquals("B25", list[7].dest)
        assertEquals(1, list[7].colli)
        assertEquals(15.0, list[7].weight ?: 0.0, 0.001)
    }

    @Test
    fun testFedExLabelWithNoiseCandidates() {
        val fedexLabelText = """
            FedEx Express
            SHIP DATE: 15AUG26
            ACTWGT: 2.50 LB
            CAD: 108920194/WSXI3100
            REF: PO 987654321098
            PHONE: 501234567890
            POSTAL: 02-672
            TRK# 7948 0175 0851
            FORM 0201
            TO WAREHOUSE PATTON
        """.trimIndent()

        val report = AwbValidator.parseDocumentCandidatesWithDebug(fedexLabelText)
        assertEquals("FEDEX", report.detectedCarrier)
        assertEquals("794801750851", report.chosenTrackingNumber)

        val entries = AwbValidator.extractSmartPackageEntriesFromText(fedexLabelText, emptyList())
        assertEquals(1, entries.size)
        assertEquals("794801750851", entries[0].awb)
        assertEquals("PATON", entries[0].dest)
    }

    @Test
    fun testDhlLabelWithNoiseCandidates() {
        val dhlLabelText = """
            DHL Express
            Date: 12.08.2026
            Tel: 2284910293
            Invoice: 9918273645
            WAYBILL 4738291014
            Pieces: 2
            Weight: 5.2 kg
            Dest: B25
        """.trimIndent()

        val report = AwbValidator.parseDocumentCandidatesWithDebug(dhlLabelText)
        assertEquals("DHL", report.detectedCarrier)
        assertEquals("4738291014", report.chosenTrackingNumber)

        val entries = AwbValidator.extractSmartPackageEntriesFromText(dhlLabelText, emptyList())
        assertEquals(1, entries.size)
        assertEquals("4738291014", entries[0].awb)
        assertEquals(2, entries[0].colli)
        assertEquals(5.2, entries[0].weight ?: 0.0, 0.001)
        assertEquals("B25", entries[0].dest)
    }

    @Test
    fun testMultiNumberDocumentRejection() {
        val noisyDoc = """
            FAKTURA VAT NR: 123456789012
            NIP: 5261040828
            DATA: 2026-08-15
            KOD POCZTOWY: 00-950
            TEL: 601234567890
            TOTAL: 1250.00 PLN
        """.trimIndent()

        val report = AwbValidator.parseDocumentCandidatesWithDebug(noisyDoc)
        // No valid tracking context keywords -> chosen tracking should be null or require confirmation
        assertNull(report.chosenTrackingNumber)
        val entries = AwbValidator.extractSmartPackageEntriesFromText(noisyDoc, emptyList())
        assertTrue(entries.isEmpty())
    }

    @Test
    fun testCandidateValidationEnforcement() {
        val validCandidate = com.example.data.TrackingCandidate(
            carrier = "FEDEX",
            trackingNumber = "794801750851",
            score = 90,
            isValid = true
        )
        assertTrue(AwbValidator.validateTrackingCandidate(validCandidate))

        val invalidCandidate = com.example.data.TrackingCandidate(
            carrier = "FEDEX",
            trackingNumber = "123456789012",
            score = 20,
            isValid = false,
            rejectionReason = "Numer telefonu"
        )
        assertFalse(AwbValidator.validateTrackingCandidate(invalidCandidate))
    }

    @Test
    fun testDhlWaybillWithSpacesAndNoise() {
        val dhlLabel = """
            DHL EXPRESS
            FROM: JOHN DOE
            TEL: (123) 456-7890
            POSTAL: 54-610 PL-WRO-GTO
            WAYBILL 47 4503 5514
            PIECE: 1 OF 3
            WEIGHT: 2.0 lbs
            TO: PATTON
        """.trimIndent()

        val report = AwbValidator.parseDocumentCandidatesWithDebug(dhlLabel)
        assertEquals("DHL", report.detectedCarrier)
        assertEquals("4745035514", report.chosenTrackingNumber)

        val entries = AwbValidator.extractSmartPackageEntriesFromText(dhlLabel, emptyList())
        assertEquals(1, entries.size)
        assertEquals("4745035514", entries[0].awb)
        assertEquals(3, entries[0].colli)
        assertEquals("PATON", entries[0].dest)
    }

    @Test
    fun testUserReportedEmailScenarioWithCommasAndSemicolons() {
        val emailBody = """
            Data numery paczek
            1111111111;2;30
            111233442333 2 3
            333333333333,2,30
            555554444445;2
        """.trimIndent()

        val list = AwbValidator.extractPackageEntriesFromText(emailBody)
        assertEquals(4, list.size)

        // 1111111111;2;30
        assertEquals("1111111111", list[0].awb)
        assertEquals(2, list[0].colli)
        assertEquals(30.0, list[0].weight ?: 0.0, 0.001)

        // 111233442333 2 3
        assertEquals("111233442333", list[1].awb)
        assertEquals(2, list[1].colli)
        assertEquals(3.0, list[1].weight ?: 0.0, 0.001)

        // 333333333333,2,30 - Must NOT generate fake 3333333230 or 2.3kg!
        assertEquals("333333333333", list[2].awb)
        assertEquals(2, list[2].colli)
        assertEquals(30.0, list[2].weight ?: 0.0, 0.001)

        // 555554444445;2
        assertEquals("555554444445", list[3].awb)
        assertEquals(2, list[3].colli)
        assertNull(list[3].weight)
    }

    @Test
    fun testAwbSanitizationAndBarcodeCleaning() {
        assertEquals("1234567890", AwbValidator.cleanAwb("  1234567890  "))
        assertEquals("794801750851", AwbValidator.cleanAwb("7948 0175 0851"))
        
        // Barcode with prefix/whitespace/special chars
        val cleaned = AwbValidator.cleanAwb("AWB: 9876543210")
        assertEquals("9876543210", cleaned)
    }

    @Test
    fun testCarrierIdentification() {
        assertEquals("FEDEX", AwbValidator.validateAwbCarrier("794801750851").carrier)
        assertEquals("FEDEX", AwbValidator.validateAwbCarrier("987654321012").carrier)
        assertEquals("DHL", AwbValidator.validateAwbCarrier("1234567890").carrier)
        assertTrue(AwbValidator.validateAwbCarrier("1234567890").valid)
        assertTrue(AwbValidator.validateAwbCarrier("794801750851").valid)
    }

    @Test
    fun testQuotedCsvAndDecimalCommaSeparators() {
        // Quoted CSV with decimal comma: "111111111111","2","14,5"
        val q1 = AwbValidator.parseSingleStructuredLine("\"111111111111\",\"2\",\"14,5\"")
        assertNotNull(q1)
        assertEquals("111111111111", q1?.awb)
        assertEquals(2, q1?.colli)
        assertEquals(14.5, q1?.weight ?: 0.0, 0.001)

        // Quoted semicolon CSV: "111111111111";"2";"14,5"
        val q2 = AwbValidator.parseSingleStructuredLine("\"111111111111\";\"2\";\"14,5\"")
        assertNotNull(q2)
        assertEquals("111111111111", q2?.awb)
        assertEquals(2, q2?.colli)
        assertEquals(14.5, q2?.weight ?: 0.0, 0.001)

        // Comma-delimited unquoted with decimal comma: 111111111111,2,14,5
        val p1 = AwbValidator.parseSingleStructuredLine("111111111111,2,14,5")
        assertNotNull(p1)
        assertEquals("111111111111", p1?.awb)
        assertEquals(2, p1?.colli)
        assertEquals(14.5, p1?.weight ?: 0.0, 0.001)

        // Spaces with decimal comma: 111111111111 2 14,5
        val p2 = AwbValidator.parseSingleStructuredLine("111111111111 2 14,5")
        assertNotNull(p2)
        assertEquals("111111111111", p2?.awb)
        assertEquals(2, p2?.colli)
        assertEquals(14.5, p2?.weight ?: 0.0, 0.001)

        // Semicolon with sector, colli, decimal weight: 111111111111;PATON;1;15,5
        val p3 = AwbValidator.parseSingleStructuredLine("111111111111;PATON;1;15,5")
        assertNotNull(p3)
        assertEquals("111111111111", p3?.awb)
        assertEquals("PATON", p3?.dest)
        assertEquals(1, p3?.colli)
        assertEquals(15.5, p3?.weight ?: 0.0, 0.001)
    }

    @Test
    fun testEmailHtmlTableConversion() {
        val htmlEmail = """
            <html>
                <body>
                    <p>Awizacja przesyłek na dzień dzisiejszy:</p>
                    <table>
                        <tr><th>AWB</th><th>Colli</th><th>Waga</th></tr>
                        <tr><td>1234567890</td><td>2</td><td>14.5 kg</td></tr>
                        <tr><td>794801750851</td><td>1</td><td>30 kg</td></tr>
                    </table>
                </body>
            </html>
        """.trimIndent()

        val text = com.example.service.ImapMailService.convertHtmlToStructuredText(htmlEmail)
        val entries = AwbValidator.extractPackageEntriesFromText(text)
        assertEquals(2, entries.size)
        assertEquals("1234567890", entries[0].awb)
        assertEquals(2, entries[0].colli)
        assertEquals(14.5, entries[0].weight ?: 0.0, 0.001)

        assertEquals("794801750851", entries[1].awb)
        assertEquals(1, entries[1].colli)
        assertEquals(30.0, entries[1].weight ?: 0.0, 0.001)
    }

    @Test
    fun testDhlAndFedExSupportedAwbLengths() {
        val dhl10 = "1234567890"
        val fedex12 = "123456789012"
        val fedex15 = "123456789012345"
        val fedex20 = "12345678901234567890"
        val fedex22 = "1234567890123456789012"

        assertTrue(AwbValidator.isDhl(dhl10))
        assertFalse(AwbValidator.isFedEx(dhl10))

        listOf(fedex12, fedex15, fedex20, fedex22).forEach { awb ->
            assertTrue("Expected FedEx match for $awb", AwbValidator.isFedEx(awb))
            assertFalse("Expected non-DHL match for $awb", AwbValidator.isDhl(awb))
        }
    }

    @Test
    fun testZebraZplLabelGenerationAndDimensions() {
        val cfg = com.example.data.ZebraPrinterConfig(
            ipAddress = "192.168.1.150",
            port = 9100,
            labelWidthMm = 100,
            labelHeightMm = 150,
            dpi = 203,
            darkness = 20,
            printSpeed = 4,
            useUtf8Polish = true
        )
        val draft = com.example.data.PrintLabelDraft(
            awb = "1234567890",
            carrier = "DHL",
            sector = "PATON",
            colliIndex = 1,
            colliTotal = 3,
            weightKg = 14.5,
            operatorName = "Piotr",
            timestamp = "12:30",
            note = "Uwaga szkło",
            copies = 2,
            barcodeType = com.example.data.LabelBarcodeType.BOTH
        )

        val zpl = com.example.service.ZebraZplService.buildLabelZpl(draft, cfg)
        assertTrue(zpl.contains("^XA"))
        assertTrue(zpl.contains("^CI28"))
        assertTrue(zpl.contains("^PW800"))
        assertTrue(zpl.contains("^LL1200"))
        assertTrue(zpl.contains("~SD20"))
        assertTrue(zpl.contains("^PR4"))
        assertTrue(zpl.contains("^PON"))
        assertTrue(zpl.contains("^BCN,184,Y,N,N^FD1234567890^FS"))
        assertTrue(zpl.contains("^BQN,2,6^FDQA,1234567890^FS"))
        assertTrue(zpl.contains("1/3 szt."))
        assertTrue(zpl.contains("14.5 kg"))
        assertTrue(zpl.contains("^PQ2,0,1,Y"))
        assertTrue(zpl.endsWith("^XZ"))
    }

    @Test
    fun testZebraPolishTransliterationAndMultiColliSeries() {
        val cfg = com.example.data.ZebraPrinterConfig(useUtf8Polish = false)
        val draft = com.example.data.PrintLabelDraft(
            awb = "794801750851",
            carrier = "FEDEX",
            sector = "B25",
            colliIndex = 1,
            colliTotal = 3,
            note = "Półka żółta ąęłńóśźż",
            printAllMultiColliSeries = true
        )

        val batchZpl = com.example.service.ZebraZplService.buildBatchZpl(draft, cfg)
        assertTrue(batchZpl.contains("^CI0"))
        assertTrue(batchZpl.contains("Polka zolta aelnoszz"))
        assertTrue(batchZpl.contains("1/3 szt."))
        assertTrue(batchZpl.contains("2/3 szt."))
        assertTrue(batchZpl.contains("3/3 szt."))
    }

    @Test
    fun testZebraCustomRawZplPlaceholdersAndHostStatus() {
        val cfg = com.example.data.ZebraPrinterConfig(useUtf8Polish = true)
        val draft = com.example.data.PrintLabelDraft(
            awb = "9988776655",
            sector = "WC",
            carrier = "DHL",
            colliIndex = 2,
            colliTotal = 2,
            weightKg = 8.0,
            note = "Pilne",
            locationSlot = "RAMPA 3",
            referenceCode = "ZLC-99",
            isPriority = true,
            isFragile = true,
            useCustomRawZpl = true,
            rawZplOverride = "^XA^FO50,50^FD{{AWB}}-{{SECTOR}}-{{COLLI}}-{{LOCATION}}-{{REF}}-{{FLAGS}}-{{NOTE}}^FS^XZ"
        )
        val zpl = com.example.service.ZebraZplService.buildBatchZpl(draft, cfg)
        assertEquals("^XA^FO50,50^FD9988776655-WC-2/2 szt.-RAMPA 3-ZLC-99-PRIORYTET • OSTROZNIE SZKLO-Pilne^FS^XZ", zpl)

        val healthy = com.example.service.ZebraZplService.parseHostStatusLines(
            listOf("030,0,0,1200,000,0,0,0,000,0,0,0")
        )
        assertTrue(healthy.contains("ONLINE"))

        val paperOut = com.example.service.ZebraZplService.parseHostStatusLines(
            listOf("030,1,1,1200,000,0,0,0,000,0,0,0")
        )
        assertTrue(paperOut.contains("BRAK PAPIERU"))
        assertTrue(paperOut.contains("PAUZA"))
    }

    @Test
    fun testZebraDpiScalingOrientationPriorityAndMultiPackageBatch() {
        val cfg300 = com.example.data.ZebraPrinterConfig(
            labelWidthMm = 100,
            labelHeightMm = 150,
            dpi = 300,
            invertOrientation = true,
            useUtf8Polish = true
        )
        val expressDraft = com.example.data.PrintLabelDraft(
            awb = "794801750851123456",
            carrier = "FEDEX",
            sector = "PATON",
            timestamp = "29.11.2026 14:30",
            referenceCode = "ZLC-771",
            isPriority = true,
            isFragile = true,
            layoutStyle = com.example.data.LabelLayoutStyle.EXPRESS_BOLD
        )

        val zpl300 = com.example.service.ZebraZplService.buildLabelZpl(expressDraft, cfg300)
        assertTrue(zpl300.contains("^PW1200"))
        assertTrue(zpl300.contains("^LL1800"))
        assertTrue(zpl300.contains("^POI"))
        assertTrue(zpl300.contains("!!! PRIORYTET !!!"))
        assertTrue(zpl300.contains("OSTROZNIE - SZKLO"))
        assertTrue(zpl300.contains("DATA I GODZINA"))
        assertTrue(zpl300.contains("29.11.2026 14:30"))
        assertTrue(zpl300.contains("ZLC-771"))
        assertTrue(zpl300.contains("300 DPI"))

        val cfg100x100 = com.example.data.ZebraPrinterConfig(
            labelWidthMm = 100,
            labelHeightMm = 100,
            dpi = 203
        )
        val squareZpl = com.example.service.ZebraZplService.buildLabelZpl(
            com.example.data.PrintLabelDraft(awb = "1234567890", sector = "B10"),
            cfg100x100
        )
        assertTrue(squareZpl.contains("^PW800"))
        assertTrue(squareZpl.contains("^LL800"))

        val batchMulti = com.example.service.ZebraZplService.buildMultiPackageBatchZpl(
            listOf(
                com.example.data.PrintLabelDraft(awb = "1111111111", sector = "PATON", colliTotal = 2, printAllMultiColliSeries = true),
                com.example.data.PrintLabelDraft(awb = "2222222222", sector = "B25", colliTotal = 1)
            ),
            cfg100x100
        )
        assertTrue(batchMulti.contains("1111111111"))
        assertTrue(batchMulti.contains("2/2 szt."))
        assertTrue(batchMulti.contains("2222222222"))
    }

    @Test
    fun testBarcodeEncoderValidationChecksumsAndPatterns() {
        // EAN-13 check digit & normalization
        assertEquals(3, com.example.service.BarcodeEncoder.computeEan13CheckDigit("590123456789"))
        assertEquals("5901234567893", com.example.service.BarcodeEncoder.normalizeEan13("590123456789"))
        assertEquals("5901234567893", com.example.service.BarcodeEncoder.normalizeEan13("5901234567899"))

        val badEan = com.example.service.BarcodeEncoder.validateBarcodePayload(
            symbology = com.example.service.BarcodeSymbology.EAN_13,
            rawValue = "5901234567899",
            labelWidthMm = 100,
            dpi = 203,
            moduleWidth = 3
        )
        assertFalse(badEan.isValid)
        assertEquals("5901234567893", badEan.suggestedFixValue)

        // Code 39 invalid character sanitization
        val badCode39 = com.example.service.BarcodeEncoder.validateBarcodePayload(
            symbology = com.example.service.BarcodeSymbology.CODE_39,
            rawValue = "a1#b2",
            labelWidthMm = 100,
            dpi = 203,
            moduleWidth = 2
        )
        assertFalse(badCode39.isValid)
        assertEquals("A1B2", badCode39.suggestedFixValue)

        // ITF-14 odd digit leading zero padding
        val oddItf = com.example.service.BarcodeEncoder.validateBarcodePayload(
            symbology = com.example.service.BarcodeSymbology.ITF_14,
            rawValue = "12345",
            labelWidthMm = 100,
            dpi = 203,
            moduleWidth = 3
        )
        assertTrue(oddItf.isValid)
        assertEquals("012345", oddItf.sanitizedValue)

        // Narrow 203 DPI density warning for wide Code 128
        val dense128 = com.example.service.BarcodeEncoder.validateBarcodePayload(
            symbology = com.example.service.BarcodeSymbology.CODE_128,
            rawValue = "VERY-LONG-WAREHOUSE-BARCODE-PAYLOAD-1234567890",
            labelWidthMm = 100,
            dpi = 203,
            moduleWidth = 4
        )
        assertTrue(dense128.isDensityWarning)

        // Deterministic 1D bar run-length patterns
        listOf(
            com.example.service.BarcodeSymbology.CODE_128 to "AWB-12345",
            com.example.service.BarcodeSymbology.CODE_39 to "A1-B02",
            com.example.service.BarcodeSymbology.EAN_13 to "5901234567893",
            com.example.service.BarcodeSymbology.ITF_14 to "10590123456789"
        ).forEach { (sym, value) ->
            val barsA = com.example.service.BarcodeEncoder.encode1DBars(sym, value)
            val barsB = com.example.service.BarcodeEncoder.encode1DBars(sym, value)
            assertTrue("Expected non-empty bars for $sym", barsA.isNotEmpty())
            assertEquals("Expected deterministic encoding for $sym", barsA, barsB)
            assertTrue("All bar widths must be positive for $sym", barsA.all { it > 0 })
        }

        // Serial token formatting
        assertEquals("0010", com.example.service.BarcodeEncoder.formatSerialToken(start = 10, step = 5, iterationIndex = 0, padDigits = 4))
        assertEquals("0015", com.example.service.BarcodeEncoder.formatSerialToken(start = 10, step = 5, iterationIndex = 1, padDigits = 4))
        assertEquals("0020", com.example.service.BarcodeEncoder.formatSerialToken(start = 10, step = 5, iterationIndex = 2, padDigits = 4))
    }

    @Test
    fun testCustomBlockDesignZplAllSymbologiesBordersAndSerialSeries() {
        val cfg = com.example.data.ZebraPrinterConfig(
            labelWidthMm = 100,
            labelHeightMm = 150,
            dpi = 203,
            useUtf8Polish = true
        )
        val blocks = listOf(
            com.example.data.LabelBlock(
                id = "b_hdr",
                type = com.example.data.LabelBlockType.HEADER_BANNER,
                text = "SERIA {{SEQ}} • {{SECTOR}}",
                bannerStyle = com.example.data.BannerVisualStyle.INVERTED_SOLID
            ),
            com.example.data.LabelBlock(
                id = "b_c39",
                type = com.example.data.LabelBlockType.BARCODE,
                barcodeSymbology = com.example.service.BarcodeSymbology.CODE_39,
                barcodeData = "REG-{{SEQ}}",
                barcodeHeightDots = 100,
                barcodeModuleWidth = 2
            ),
            com.example.data.LabelBlock(
                id = "b_ean",
                type = com.example.data.LabelBlockType.BARCODE,
                barcodeSymbology = com.example.service.BarcodeSymbology.EAN_13,
                barcodeData = "5901234567893",
                barcodeHeightDots = 110,
                barcodeModuleWidth = 3
            ),
            com.example.data.LabelBlock(
                id = "b_itf",
                type = com.example.data.LabelBlockType.BARCODE,
                barcodeSymbology = com.example.service.BarcodeSymbology.ITF_14,
                barcodeData = "10590123456789",
                barcodeHeightDots = 100,
                barcodeModuleWidth = 3,
                barcodeBearerFrame = true
            ),
            com.example.data.LabelBlock(
                id = "b_dm",
                type = com.example.data.LabelBlockType.BARCODE,
                barcodeSymbology = com.example.service.BarcodeSymbology.DATA_MATRIX,
                barcodeData = "DM-{{AWB}}-{{SEQ}}",
                barcodeModuleWidth = 5
            ),
            com.example.data.LabelBlock(
                id = "b_pdf",
                type = com.example.data.LabelBlockType.BARCODE,
                barcodeSymbology = com.example.service.BarcodeSymbology.PDF417,
                barcodeData = "PDF417-{{AWB}}-{{SECTOR}}",
                barcodeModuleWidth = 3
            )
        )

        val doubleDesignDraft = com.example.data.PrintLabelDraft(
            awb = "794801750851",
            sector = "PATON",
            isCustomBlockMode = true,
            serialEnabled = true,
            serialStart = 1,
            serialStep = 1,
            serialCount = 3,
            serialPadDigits = 4,
            customDesign = com.example.data.CustomLabelDesign(
                borderStyle = com.example.data.LabelBorderStyle.DOUBLE,
                marginDots = 24,
                density = com.example.data.LabelDensityPreset.COMPACT,
                blocks = blocks
            )
        )

        val batchZpl = com.example.service.ZebraZplService.buildBatchZpl(doubleDesignDraft, cfg)
        assertTrue(batchZpl.contains("^B3N,N,100,Y,N^FDREG-0001^FS"))
        assertTrue(batchZpl.contains("REG-0002"))
        assertTrue(batchZpl.contains("REG-0003"))
        assertTrue(batchZpl.contains("^BEN,110,Y,N^FD5901234567893^FS"))
        assertTrue(batchZpl.contains("^B2N,100,Y,N,N^FD10590123456789^FS"))
        assertTrue(batchZpl.contains("^GB"))
        assertTrue(batchZpl.contains("^BXN,5,200^FDDM-794801750851-0001^FS"))
        assertTrue(batchZpl.contains("^B7N,"))
        // Double border creates two ^GB boxes at margin 24 and inset 32
        assertTrue(batchZpl.contains("^FO24,24^GB752,1152,5^FS"))
        assertTrue(batchZpl.contains("^FO32,32^GB736,1136,3^FS"))

        val cornersDraft = doubleDesignDraft.copy(
            serialEnabled = false,
            customDesign = doubleDesignDraft.customDesign.copy(
                borderStyle = com.example.data.LabelBorderStyle.CORNERS_ONLY
            )
        )
        val cornersZpl = com.example.service.ZebraZplService.buildCustomDesignZpl(cornersDraft, cfg)
        assertTrue(cornersZpl.contains("^FO24,24^GB44,5,5^FS"))
        assertTrue(cornersZpl.contains("^FO24,24^GB5,44,5^FS"))
    }

    @Test
    fun testZebraSocketServiceLoopbackRawZplDeliveryAndHostStatus() = kotlinx.coroutines.runBlocking {
        // 1. Validation failures
        val blankIpRes = com.example.service.ZebraSocketService.sendZpl(ip = "  ", port = 9100, zpl = "^XA^XZ")
        assertTrue(blankIpRes.isFailure)

        val badPortRes = com.example.service.ZebraSocketService.sendZpl(ip = "127.0.0.1", port = 70000, zpl = "^XA^XZ")
        assertTrue(badPortRes.isFailure)

        val blankZplRes = com.example.service.ZebraSocketService.sendZpl(ip = "127.0.0.1", port = 9100, zpl = "   ")
        assertTrue(blankZplRes.isFailure)

        // 2. Real loopback TCP ServerSocket verifying UTF-8 ZPL streaming
        java.net.ServerSocket(0, 5, java.net.InetAddress.getLoopbackAddress()).use { server ->
            val port = server.localPort
            val receivedUtf8 = java.util.concurrent.CompletableFuture<String>()
            val acceptThread = Thread {
                server.accept().use { client ->
                    val bytes = client.getInputStream().readBytes()
                    receivedUtf8.complete(String(bytes, Charsets.UTF_8))
                }
            }
            acceptThread.start()

            val zplPayload = "^XA\n^CI28\n^FO40,40^FDZażółć gęślą jaźń^FS\n^XZ"
            val sendRes = com.example.service.ZebraSocketService.sendZpl(
                ip = "127.0.0.1",
                port = port,
                zpl = zplPayload,
                useUtf8Polish = true
            )
            assertTrue(sendRes.isSuccess)
            val job = sendRes.getOrThrow()
            assertEquals("UTF-8", job.encodingName)
            assertEquals(zplPayload.toByteArray(Charsets.UTF_8).size, job.bytesSent)
            assertEquals(zplPayload, receivedUtf8.get(3, java.util.concurrent.TimeUnit.SECONDS))
            acceptThread.join(2000)

            // 3. US-ASCII transliteration mode over TCP socket
            val receivedAscii = java.util.concurrent.CompletableFuture<String>()
            val asciiThread = Thread {
                server.accept().use { client ->
                    val bytes = client.getInputStream().readBytes()
                    receivedAscii.complete(String(bytes, Charsets.US_ASCII))
                }
            }
            asciiThread.start()

            val asciiRes = com.example.service.ZebraSocketService.sendZpl(
                ip = "127.0.0.1",
                port = port,
                zpl = "^XA^FDPółka^FS^XZ",
                useUtf8Polish = false
            )
            assertTrue(asciiRes.isSuccess)
            assertEquals("US-ASCII", asciiRes.getOrThrow().encodingName)
            assertEquals("^XA^FDPolka^FS^XZ", receivedAscii.get(3, java.util.concurrent.TimeUnit.SECONDS))
            asciiThread.join(2000)

            // 4. ~HS Host Status query + pre-print guard when paper is out & head is up
            val hsRequestSeen = java.util.concurrent.CompletableFuture<String>()
            val hsThread = Thread {
                server.accept().use { client ->
                    val reader = client.getInputStream().bufferedReader(Charsets.US_ASCII)
                    val req = reader.readLine()
                    hsRequestSeen.complete(req)
                    val out = client.getOutputStream()
                    // Line 1: paperOut=1 (index 1), paused=0
                    out.write("\u0002030,1,0,1200,000,0,0,0,000,0,0,0\u0003\r\n".toByteArray(Charsets.US_ASCII))
                    // Line 2: headUp=1 (index 2), ribbonOut=1 (index 3)
                    out.write("\u0002000,0,1,1,0,2,6,0,00000000,1,000\u0003\r\n".toByteArray(Charsets.US_ASCII))
                    out.write("\u00021234,0\u0003\r\n".toByteArray(Charsets.US_ASCII))
                    out.flush()
                }
            }
            hsThread.start()

            val statusRes = com.example.service.ZebraSocketService.queryHostStatus(ip = "127.0.0.1", port = port)
            assertTrue(statusRes.isSuccess)
            assertEquals("~HS", hsRequestSeen.get(3, java.util.concurrent.TimeUnit.SECONDS))
            val status = statusRes.getOrThrow()
            assertTrue(status.paperOut)
            assertTrue(status.headUp)
            assertTrue(status.ribbonOut)
            assertTrue(status.hasBlockingAlert)
            assertTrue(status.alerts.contains("BRAK PAPIERU"))
            assertTrue(status.alerts.contains("OTWARTA GŁOWICA"))
            hsThread.join(2000)

            // 5. verifyHostStatusFirst = true aborts print cleanly when paper is out
            val guardThread = Thread {
                server.accept().use { client ->
                    client.getInputStream().bufferedReader(Charsets.US_ASCII).readLine()
                    val out = client.getOutputStream()
                    out.write("\u0002030,1,0,1200,000,0,0,0,000,0,0,0\u0003\r\n".toByteArray(Charsets.US_ASCII))
                    out.flush()
                }
            }
            guardThread.start()
            val guardedPrint = com.example.service.ZebraSocketService.sendZpl(
                ip = "127.0.0.1",
                port = port,
                zpl = "^XA^XZ",
                verifyHostStatusFirst = true
            )
            assertTrue(guardedPrint.isFailure)
            assertTrue(guardedPrint.exceptionOrNull()?.message?.contains("BRAK PAPIERU") == true)
            guardThread.join(2000)
        }
    }

    @Test
    fun testQuickBarcodeSelectorValidationAndDataMatrixZpl() {
        // 1. Empty payload must fail validation (must NOT mask as valid default)
        listOf(
            com.example.service.BarcodeSymbology.CODE_128,
            com.example.service.BarcodeSymbology.QR_CODE,
            com.example.service.BarcodeSymbology.DATA_MATRIX,
            com.example.service.BarcodeSymbology.CODE_39
        ).forEach { sym ->
            val emptyRes = com.example.service.BarcodeEncoder.validateBarcodePayload(
                symbology = sym,
                rawValue = "   ",
                labelWidthMm = 100,
                dpi = 203,
                moduleWidth = 3
            )
            assertFalse("Empty payload must fail for $sym", emptyRes.isValid)
        }

        // 2. Code 128 rejects Polish diacritics & ZPL control delimiters with suggested auto-fix
        val nonAscii128 = com.example.service.BarcodeEncoder.validateBarcodePayload(
            symbology = com.example.service.BarcodeSymbology.CODE_128,
            rawValue = "AWB-ŻÓŁĆ^1",
            labelWidthMm = 100,
            dpi = 203,
            moduleWidth = 3
        )
        assertFalse(nonAscii128.isValid)
        assertEquals("AWB-ZOLC1", nonAscii128.suggestedFixValue)

        // 3. Data Matrix density warning (>120 chars) & hard limit (>500 chars) + ZPL delimiter guard
        val dmWarn = com.example.service.BarcodeEncoder.validateBarcodePayload(
            symbology = com.example.service.BarcodeSymbology.DATA_MATRIX,
            rawValue = "A".repeat(140),
            labelWidthMm = 100,
            dpi = 203,
            moduleWidth = 5
        )
        assertTrue(dmWarn.isValid)
        assertTrue(dmWarn.isDensityWarning)

        val dmHardFail = com.example.service.BarcodeEncoder.validateBarcodePayload(
            symbology = com.example.service.BarcodeSymbology.DATA_MATRIX,
            rawValue = "A".repeat(520),
            labelWidthMm = 100,
            dpi = 203,
            moduleWidth = 5
        )
        assertFalse(dmHardFail.isValid)

        val dmCaret = com.example.service.BarcodeEncoder.validateBarcodePayload(
            symbology = com.example.service.BarcodeSymbology.DATA_MATRIX,
            rawValue = "DM~123^456",
            labelWidthMm = 100,
            dpi = 203,
            moduleWidth = 5
        )
        assertFalse(dmCaret.isValid)
        assertEquals("DM123456", dmCaret.suggestedFixValue)

        // 4. Combined symbology validation (128 + Data Matrix)
        val comboInvalid = com.example.service.BarcodeEncoder.validateSymbologies(
            symbologies = listOf(
                com.example.service.BarcodeSymbology.CODE_128,
                com.example.service.BarcodeSymbology.DATA_MATRIX
            ),
            rawValue = "PACZKA-ŁÓDŹ",
            labelWidthMm = 100,
            dpi = 203,
            moduleWidth = 3
        )
        assertFalse(comboInvalid.isValid)
        assertEquals("PACZKA-LODZ", comboInvalid.suggestedFixValue)

        val comboValid = com.example.service.BarcodeEncoder.validateSymbologies(
            symbologies = listOf(
                com.example.service.BarcodeSymbology.CODE_128,
                com.example.service.BarcodeSymbology.DATA_MATRIX
            ),
            rawValue = "1234567890",
            labelWidthMm = 100,
            dpi = 203,
            moduleWidth = 3
        )
        assertTrue(comboValid.isValid)
        assertTrue(comboValid.statusMessage.contains("CODE 128 + DATA MATRIX"))

        // 5. Quick label ZPL output for DATA_MATRIX and CODE128_DATA_MATRIX + compact 100x50mm scaling
        val cfg150 = com.example.data.ZebraPrinterConfig(labelWidthMm = 100, labelHeightMm = 150, dpi = 203)
        val dmOnlyZpl = com.example.service.ZebraZplService.buildLabelZpl(
            com.example.data.PrintLabelDraft(
                awb = "DM-987654321",
                sector = "PATON",
                barcodeType = com.example.data.LabelBarcodeType.DATA_MATRIX
            ),
            cfg150
        )
        assertFalse(dmOnlyZpl.contains("^BCN"))
        assertTrue(dmOnlyZpl.contains("^BXN,7,200^FDDM-987654321^FS"))

        val comboZpl = com.example.service.ZebraZplService.buildLabelZpl(
            com.example.data.PrintLabelDraft(
                awb = "1234567890",
                sector = "B25",
                barcodeType = com.example.data.LabelBarcodeType.CODE128_DATA_MATRIX
            ),
            cfg150
        )
        assertTrue(comboZpl.contains("^BCN,184,Y,N,N^FD1234567890^FS"))
        assertTrue(comboZpl.contains("^BXN,7,200^FD1234567890^FS"))

        val cfg50 = com.example.data.ZebraPrinterConfig(labelWidthMm = 100, labelHeightMm = 50, dpi = 203)
        val compactDmZpl = com.example.service.ZebraZplService.buildLabelZpl(
            com.example.data.PrintLabelDraft(
                awb = "1234567890",
                sector = "WC",
                barcodeType = com.example.data.LabelBarcodeType.DATA_MATRIX
            ),
            cfg50
        )
        assertTrue(compactDmZpl.contains("^LL400"))
        assertTrue(compactDmZpl.contains("^BXN,4,200^FD1234567890^FS"))
    }
}
