package com.example.data

import androidx.annotation.Keep
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

@Keep
@IgnoreExtraProperties
data class PackageModel(
    @DocumentId val id: String = "",
    val awb: String = "",
    val colli: Int? = null,
    val weight: Double? = null,
    val scanned: Int = 0,
    val status: String = "ZOSTAJE", // Status magazynowy: "ZOSTAJE" (stan fizyczny), "OCZEKIWANIE" (stan wirtualny)
    val dest: String = "BRAK",      // Rejestr sektorów: "PATON", "B25", "B10", "WC", "BRAK"
    val dateIn: String = "",
    val historyTime: String? = null, // if issued
    val source: String = "MANUAL",    // "MANUAL", "PASTE", "FILE", "OCR", "SCAN_RECEIPT", "SCAN_ZONE"
    val colliSource: String = "NONE",
    val weightSource: String = "NONE"
)

data class StagedItem(
    val id: String = "",
    val type: String = "inbound",    // "inbound" (Paczka) or "sector" (Sektor)
    val awb: String = "",
    val colli: Int? = null,
    val weight: Double? = null,
    val dest: String = "BRAK",
    val sourceKind: String = "manual", // "manual", "paste", "file", "ocr"
    val flowStatus: String = "ZOSTAJE",// "ZOSTAJE", "OCZEKIWANIE"
    val status: String = "ok",         // "ok", "review"
    val issues: List<String> = emptyList(),
    val note: String = "OK",
    val colliSource: String = "NONE",
    val weightSource: String = "NONE"
)

data class GalleryImage(
    val id: Long = System.currentTimeMillis(),
    val time: String = "",
    val base64Data: String = ""
)

@Keep
@IgnoreExtraProperties
data class WarehouseLogEntry(
    val id: String = java.util.UUID.randomUUID().toString(),
    val timestamp: String = "",
    val type: String = "SCAN", // "SCAN", "STATUS_CHANGE", "ERROR", "SYNC", "SYSTEM"
    val message: String = "",
    val details: String = "",
    val user: String = "MAG-01"
)
