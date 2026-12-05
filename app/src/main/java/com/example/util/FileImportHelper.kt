package com.example.util

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.BufferedInputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.zip.ZipInputStream

object FileImportHelper {

    fun readStreamToText(inputStream: InputStream): String {
        val buffered = BufferedInputStream(inputStream)
        buffered.mark(1024)
        val header = ByteArray(4)
        val readCount = buffered.read(header, 0, 4)
        buffered.reset()

        val isZip = readCount == 4 &&
                header[0] == 'P'.code.toByte() &&
                header[1] == 'K'.code.toByte() &&
                header[2] == 0x03.toByte() &&
                header[3] == 0x04.toByte()

        return if (isZip) {
            parseXlsxZip(buffered)
        } else {
            buffered.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
        }
    }

    private fun parseXlsxZip(inputStream: InputStream): String {
        val sharedStrings = mutableListOf<String>()
        val sheetRows = mutableListOf<String>()
        val fallbackStrings = mutableListOf<String>()

        try {
            val zip = ZipInputStream(inputStream)
            var entry = zip.nextEntry
            val xmlPullParserFactory = XmlPullParserFactory.newInstance()
            xmlPullParserFactory.isNamespaceAware = false

            while (entry != null) {
                val name = entry.name.lowercase(Locale.ROOT)
                if (name.endsWith("sharedstrings.xml")) {
                    parseSharedStringsXml(zip, sharedStrings, xmlPullParserFactory)
                } else if (name.contains("worksheets/sheet") && name.endsWith(".xml")) {
                    parseSheetXml(zip, sharedStrings, sheetRows, xmlPullParserFactory)
                } else if (name.endsWith(".xml") || name.endsWith(".txt") || name.endsWith(".csv")) {
                    val bytes = zip.readBytes()
                    val text = String(bytes, StandardCharsets.UTF_8)
                    val tTagMatches = Regex("<t[^>]*>(.*?)</t>", RegexOption.DOT_MATCHES_ALL).findAll(text)
                    for (match in tTagMatches) {
                        val valStr = match.groupValues[1].trim()
                        if (valStr.isNotBlank() && !valStr.startsWith("<") && !isXmlGarbage(valStr)) {
                            fallbackStrings.add(valStr)
                        }
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        return when {
            sheetRows.isNotEmpty() -> sheetRows.joinToString("\n")
            sharedStrings.isNotEmpty() -> sharedStrings.joinToString("\n")
            fallbackStrings.isNotEmpty() -> fallbackStrings.joinToString("\n")
            else -> ""
        }
    }

    private fun parseSharedStringsXml(
        inputStream: InputStream,
        sharedStrings: MutableList<String>,
        factory: XmlPullParserFactory
    ) {
        try {
            val parser = factory.newPullParser()
            parser.setInput(inputStream, "UTF-8")
            var eventType = parser.eventType
            var inT = false
            val currentText = StringBuilder()

            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        if (parser.name.equals("t", ignoreCase = true)) {
                            inT = true
                            currentText.clear()
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (inT) {
                            currentText.append(parser.text)
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name.equals("t", ignoreCase = true)) {
                            inT = false
                            val text = currentText.toString().trim()
                            if (text.isNotBlank() && !isXmlGarbage(text)) {
                                sharedStrings.add(text)
                            } else {
                                sharedStrings.add("")
                            }
                        }
                    }
                }
                eventType = parser.next()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun parseSheetXml(
        inputStream: InputStream,
        sharedStrings: List<String>,
        sheetRows: MutableList<String>,
        factory: XmlPullParserFactory
    ) {
        try {
            val parser = factory.newPullParser()
            parser.setInput(inputStream, "UTF-8")
            var eventType = parser.eventType

            val currentRowCells = mutableListOf<String>()
            var cellType = ""
            var inV = false
            var inT = false
            val currentText = StringBuilder()

            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        when (parser.name.lowercase(Locale.ROOT)) {
                            "row" -> currentRowCells.clear()
                            "c" -> {
                                cellType = parser.getAttributeValue(null, "t") ?: ""
                            }
                            "v" -> {
                                inV = true
                                currentText.clear()
                            }
                            "t" -> {
                                inT = true
                                currentText.clear()
                            }
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (inV || inT) {
                            currentText.append(parser.text)
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        val name = parser.name.lowercase(Locale.ROOT)
                        if (name == "v") {
                            inV = false
                            val rawVal = currentText.toString().trim()
                            if (cellType == "s") {
                                val idx = rawVal.toIntOrNull()
                                if (idx != null && idx in sharedStrings.indices) {
                                    val stringVal = sharedStrings[idx]
                                    if (stringVal.isNotBlank() && !isXmlGarbage(stringVal)) {
                                        currentRowCells.add(stringVal)
                                    }
                                } else {
                                    if (rawVal.isNotBlank()) currentRowCells.add(rawVal)
                                }
                            } else {
                                if (rawVal.isNotBlank()) currentRowCells.add(rawVal)
                            }
                        } else if (name == "t" && cellType == "inlineStr") {
                            inT = false
                            val inlineVal = currentText.toString().trim()
                            if (inlineVal.isNotBlank() && !isXmlGarbage(inlineVal)) {
                                currentRowCells.add(inlineVal)
                            }
                        } else if (name == "row") {
                            if (currentRowCells.isNotEmpty()) {
                                sheetRows.add(currentRowCells.joinToString("\t"))
                            }
                        }
                    }
                }
                eventType = parser.next()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun isXmlGarbage(str: String): Boolean {
        val upper = str.uppercase(Locale.ROOT)
        return upper.contains("WORKSHEET") ||
                upper.contains("SPREADSHEETML") ||
                upper.contains("DOCUMENT") ||
                upper.contains("SCHEMA") ||
                upper.contains("RELATIONSHIP") ||
                upper.contains("OFFICE") ||
                upper.contains("MICROSOFT") ||
                upper.contains("CONTENTTYPES") ||
                upper.startsWith("PK") ||
                upper.contains("XL/WORK") ||
                upper.contains("XMLNS")
    }
}
