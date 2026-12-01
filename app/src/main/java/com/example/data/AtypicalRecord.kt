package com.example.data

import kotlinx.serialization.Serializable

/**
 * One physical package registered under a T1/MRN document.
 * The record ID is the unique KK-NST number. photoUri is device-local and is
 * intentionally excluded from Firestore writes.
 */
@Serializable
data class AtypicalRecord(
    val id: String = "",
    val documentGroupId: String = "",
    val documentNumber: String = "",
    val documentType: String = "T1",
    val carrierSide: String = "DHL",
    val packageIndex: Int = 1,
    val packageTotal: Int = 1,
    val status: String = "W MAGAZYNIE",
    val notes: String = "",
    val photoUri: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val createdBy: String = ""
)

@Serializable
data class AtypicalPendingOperation(
    val operationId: String = "",
    val kind: String = "UPSERT",
    val recordId: String = "",
    val record: AtypicalRecord? = null
)

data class AtypicalRemoteSnapshot(
    val records: List<AtypicalRecord>,
    val isFromCache: Boolean,
    val isConnected: Boolean = true,
    val errorMessage: String? = null
)
