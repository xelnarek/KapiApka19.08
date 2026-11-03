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
}


