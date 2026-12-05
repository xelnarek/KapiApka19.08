package com.example.data.sync

import android.content.Context
import android.util.Log
import com.example.data.AtypicalPendingOperation
import com.example.data.AtypicalRecord
import com.example.data.AtypicalRepository
import com.example.data.PackageModel
import com.example.data.WarehouseLogEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class PendingPackageOverlay(
    val upsertsById: Map<String, PackageModel> = emptyMap(),
    val deleteIds: Set<String> = emptySet(),
    val clearCutoffTimestamp: Long? = null
)

data class PendingGateRoleEntry(
    val opKey: String,
    val revisionId: String,
    val username: String,
    val roles: Set<String>,
    val retryCount: Int
)

/**
 * Room-backed write-ahead queue repository for buffering pending Firestore mutations
 * across offline periods, app restarts, and transient errors.
 */
class RoomFirestoreSyncQueueRepository(
    private val dao: FirestoreWriteQueueDao
) {
    constructor(context: Context) : this(SyncQueueDatabase.getInstance(context).firestoreWriteQueueDao())

    val totalPendingCount: Flow<Int> = dao.observeTotalCount()
    val packagesPendingCount: Flow<Int> = dao.observeCountForCollection(FirestoreWriteOpEntity.COLLECTION_PACKAGES)
    val atypicalPendingCount: Flow<Int> = dao.observeCountForCollection(FirestoreWriteOpEntity.COLLECTION_ATYPICAL)
    val auditPendingCount: Flow<Int> = dao.observeCountForCollection(FirestoreWriteOpEntity.COLLECTION_AUDIT_LOGS)
    val failedCount: Flow<Int> = dao.observeFailedCount()
    val allPendingOps: Flow<List<FirestoreWriteOpEntity>> = dao.observeAll()

    suspend fun enqueuePackageUpsert(pkg: PackageModel, deviceId: String = "") {
        enqueuePackageUpserts(listOf(pkg), deviceId)
    }

    suspend fun enqueuePackageUpserts(packages: List<PackageModel>, deviceId: String = "") = withContext(Dispatchers.IO) {
        if (packages.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        val ops = packages.mapNotNull { pkg ->
            val docId = pkg.id.trim().ifBlank { pkg.awb.trim() }
            if (docId.isBlank()) return@mapNotNull null
            val normalized = if (pkg.id == docId) pkg else pkg.copy(id = docId)
            FirestoreWriteOpEntity(
                opKey = FirestoreWriteOpEntity.buildOpKey(FirestoreWriteOpEntity.COLLECTION_PACKAGES, docId),
                collection = FirestoreWriteOpEntity.COLLECTION_PACKAGES,
                documentId = docId,
                operationType = FirestoreWriteOpEntity.OP_UPSERT,
                payloadJson = encodePackage(normalized),
                revisionId = UUID.randomUUID().toString(),
                clientTimestamp = now,
                deviceId = deviceId
            )
        }
        if (ops.isNotEmpty()) {
            dao.upsertAll(ops)
        }
    }

    suspend fun enqueuePackageDelete(id: String, deviceId: String = "") = withContext(Dispatchers.IO) {
        val docId = id.trim()
        if (docId.isBlank()) return@withContext
        dao.upsert(
            FirestoreWriteOpEntity(
                opKey = FirestoreWriteOpEntity.buildOpKey(FirestoreWriteOpEntity.COLLECTION_PACKAGES, docId),
                collection = FirestoreWriteOpEntity.COLLECTION_PACKAGES,
                documentId = docId,
                operationType = FirestoreWriteOpEntity.OP_DELETE,
                payloadJson = "",
                revisionId = UUID.randomUUID().toString(),
                clientTimestamp = System.currentTimeMillis(),
                deviceId = deviceId
            )
        )
    }

    suspend fun enqueueClearPackages(deviceId: String = "") = withContext(Dispatchers.IO) {
        dao.enqueueClearCollection(
            FirestoreWriteOpEntity(
                opKey = FirestoreWriteOpEntity.buildOpKey(
                    FirestoreWriteOpEntity.COLLECTION_PACKAGES,
                    FirestoreWriteOpEntity.CLEAR_DOC_ID
                ),
                collection = FirestoreWriteOpEntity.COLLECTION_PACKAGES,
                documentId = FirestoreWriteOpEntity.CLEAR_DOC_ID,
                operationType = FirestoreWriteOpEntity.OP_CLEAR_COLLECTION,
                payloadJson = "",
                revisionId = UUID.randomUUID().toString(),
                clientTimestamp = System.currentTimeMillis(),
                deviceId = deviceId
            )
        )
    }

    suspend fun enqueueAuditLog(entry: WarehouseLogEntry, deviceId: String = "") = withContext(Dispatchers.IO) {
        val docId = entry.id.trim().ifBlank { UUID.randomUUID().toString() }
        dao.upsert(
            FirestoreWriteOpEntity(
                opKey = FirestoreWriteOpEntity.buildOpKey(FirestoreWriteOpEntity.COLLECTION_AUDIT_LOGS, docId),
                collection = FirestoreWriteOpEntity.COLLECTION_AUDIT_LOGS,
                documentId = docId,
                operationType = FirestoreWriteOpEntity.OP_UPSERT,
                payloadJson = encodeAuditLog(entry.copy(id = docId)),
                revisionId = UUID.randomUUID().toString(),
                clientTimestamp = System.currentTimeMillis(),
                deviceId = deviceId
            )
        )
    }

    suspend fun enqueueGateUserRole(username: String, roles: Set<String>, deviceId: String = "") = withContext(Dispatchers.IO) {
        val cleanName = username.trim()
        if (cleanName.isBlank()) return@withContext
        val docKey = cleanName.lowercase(java.util.Locale.ROOT)
        val payload = JSONObject().apply {
            put("username", cleanName)
            put("roles", JSONArray(roles.sorted()))
        }.toString()
        dao.upsert(
            FirestoreWriteOpEntity(
                opKey = FirestoreWriteOpEntity.buildOpKey(FirestoreWriteOpEntity.COLLECTION_GATE_USER_ROLES, docKey),
                collection = FirestoreWriteOpEntity.COLLECTION_GATE_USER_ROLES,
                documentId = cleanName,
                operationType = FirestoreWriteOpEntity.OP_UPSERT,
                payloadJson = payload,
                revisionId = UUID.randomUUID().toString(),
                clientTimestamp = System.currentTimeMillis(),
                deviceId = deviceId
            )
        )
    }

    suspend fun enqueueAtypicalUpserts(records: List<AtypicalRecord>, deviceId: String = "") = withContext(Dispatchers.IO) {
        if (records.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        val ops = records.mapNotNull { record ->
            val docId = record.id.trim()
            if (docId.isBlank()) return@mapNotNull null
            FirestoreWriteOpEntity(
                opKey = FirestoreWriteOpEntity.buildOpKey(FirestoreWriteOpEntity.COLLECTION_ATYPICAL, docId),
                collection = FirestoreWriteOpEntity.COLLECTION_ATYPICAL,
                documentId = docId,
                operationType = FirestoreWriteOpEntity.OP_UPSERT,
                payloadJson = encodeAtypicalRecord(record),
                revisionId = UUID.randomUUID().toString(),
                clientTimestamp = now,
                deviceId = deviceId
            )
        }
        if (ops.isNotEmpty()) {
            dao.upsertAll(ops)
        }
    }

    suspend fun enqueueAtypicalDelete(recordId: String, deviceId: String = "") = withContext(Dispatchers.IO) {
        val docId = recordId.trim()
        if (docId.isBlank()) return@withContext
        dao.upsert(
            FirestoreWriteOpEntity(
                opKey = FirestoreWriteOpEntity.buildOpKey(FirestoreWriteOpEntity.COLLECTION_ATYPICAL, docId),
                collection = FirestoreWriteOpEntity.COLLECTION_ATYPICAL,
                documentId = docId,
                operationType = FirestoreWriteOpEntity.OP_DELETE,
                payloadJson = "",
                revisionId = UUID.randomUUID().toString(),
                clientTimestamp = System.currentTimeMillis(),
                deviceId = deviceId
            )
        )
    }

    suspend fun migrateLegacyAtypicalPendingIfEmpty(
        legacyOps: List<AtypicalPendingOperation>,
        deviceId: String = ""
    ) = withContext(Dispatchers.IO) {
        if (legacyOps.isEmpty()) return@withContext
        if (dao.getForCollection(FirestoreWriteOpEntity.COLLECTION_ATYPICAL).isNotEmpty()) return@withContext
        val now = System.currentTimeMillis()
        val migrated = legacyOps.mapIndexedNotNull { idx, legacy ->
            val docId = legacy.recordId.trim()
            if (docId.isBlank()) return@mapIndexedNotNull null
            when (legacy.kind) {
                AtypicalRepository.OP_DELETE -> FirestoreWriteOpEntity(
                    opKey = FirestoreWriteOpEntity.buildOpKey(FirestoreWriteOpEntity.COLLECTION_ATYPICAL, docId),
                    collection = FirestoreWriteOpEntity.COLLECTION_ATYPICAL,
                    documentId = docId,
                    operationType = FirestoreWriteOpEntity.OP_DELETE,
                    payloadJson = "",
                    revisionId = legacy.operationId.ifBlank { UUID.randomUUID().toString() },
                    clientTimestamp = now + idx,
                    deviceId = deviceId
                )
                AtypicalRepository.OP_UPSERT -> legacy.record?.let { rec ->
                    FirestoreWriteOpEntity(
                        opKey = FirestoreWriteOpEntity.buildOpKey(FirestoreWriteOpEntity.COLLECTION_ATYPICAL, docId),
                        collection = FirestoreWriteOpEntity.COLLECTION_ATYPICAL,
                        documentId = docId,
                        operationType = FirestoreWriteOpEntity.OP_UPSERT,
                        payloadJson = encodeAtypicalRecord(rec),
                        revisionId = legacy.operationId.ifBlank { UUID.randomUUID().toString() },
                        clientTimestamp = now + idx,
                        deviceId = deviceId
                    )
                }
                else -> null
            }
        }
        if (migrated.isNotEmpty()) {
            dao.upsertAll(migrated)
        }
    }

    suspend fun getPendingPackageOverlay(): PendingPackageOverlay = withContext(Dispatchers.IO) {
        val ops = dao.getForCollection(FirestoreWriteOpEntity.COLLECTION_PACKAGES)
        var clearCutoff: Long? = null
        val upserts = LinkedHashMap<String, PackageModel>()
        val deletes = LinkedHashSet<String>()

        ops.forEach { op ->
            when (op.operationType) {
                FirestoreWriteOpEntity.OP_CLEAR_COLLECTION -> {
                    clearCutoff = maxOf(clearCutoff ?: 0L, op.clientTimestamp)
                }
                FirestoreWriteOpEntity.OP_UPSERT -> {
                    val pkg = decodePackage(op.payloadJson)
                    if (pkg != null) {
                        deletes.remove(pkg.id)
                        upserts[pkg.id] = pkg
                    }
                }
                FirestoreWriteOpEntity.OP_DELETE -> {
                    upserts.remove(op.documentId)
                    deletes.add(op.documentId)
                }
            }
        }
        PendingPackageOverlay(
            upsertsById = upserts,
            deleteIds = deletes,
            clearCutoffTimestamp = clearCutoff
        )
    }

    suspend fun getReadyPackageOperations(
        now: Long = System.currentTimeMillis(),
        limit: Int = 400
    ): List<FirestoreWriteOpEntity> = withContext(Dispatchers.IO) {
        dao.getReadyForCollection(FirestoreWriteOpEntity.COLLECTION_PACKAGES, now, limit)
    }

    suspend fun getAllPackageOperations(): List<FirestoreWriteOpEntity> = withContext(Dispatchers.IO) {
        dao.getForCollection(FirestoreWriteOpEntity.COLLECTION_PACKAGES)
    }

    suspend fun getAllAtypicalOperations(): List<Pair<FirestoreWriteOpEntity, AtypicalPendingOperation>> =
        withContext(Dispatchers.IO) {
            dao.getForCollection(FirestoreWriteOpEntity.COLLECTION_ATYPICAL).mapNotNull { entity ->
                val op = when (entity.operationType) {
                    FirestoreWriteOpEntity.OP_DELETE -> AtypicalPendingOperation(
                        operationId = entity.revisionId,
                        kind = AtypicalRepository.OP_DELETE,
                        recordId = entity.documentId,
                        record = null
                    )
                    FirestoreWriteOpEntity.OP_UPSERT -> decodeAtypicalRecord(entity.payloadJson)?.let { rec ->
                        AtypicalPendingOperation(
                            operationId = entity.revisionId,
                            kind = AtypicalRepository.OP_UPSERT,
                            recordId = entity.documentId,
                            record = rec
                        )
                    }
                    else -> null
                }
                op?.let { entity to it }
            }
        }

    suspend fun getReadyAtypicalOperations(
        now: Long = System.currentTimeMillis(),
        limit: Int = 400
    ): List<Pair<FirestoreWriteOpEntity, AtypicalPendingOperation>> = withContext(Dispatchers.IO) {
        dao.getReadyForCollection(FirestoreWriteOpEntity.COLLECTION_ATYPICAL, now, limit).mapNotNull { entity ->
            val op = when (entity.operationType) {
                FirestoreWriteOpEntity.OP_DELETE -> AtypicalPendingOperation(
                    operationId = entity.revisionId,
                    kind = AtypicalRepository.OP_DELETE,
                    recordId = entity.documentId,
                    record = null
                )
                FirestoreWriteOpEntity.OP_UPSERT -> decodeAtypicalRecord(entity.payloadJson)?.let { rec ->
                    AtypicalPendingOperation(
                        operationId = entity.revisionId,
                        kind = AtypicalRepository.OP_UPSERT,
                        recordId = entity.documentId,
                        record = rec
                    )
                }
                else -> null
            }
            op?.let { entity to it }
        }
    }

    suspend fun getReadyAuditLogs(
        now: Long = System.currentTimeMillis(),
        limit: Int = 400
    ): List<Pair<FirestoreWriteOpEntity, WarehouseLogEntry>> = withContext(Dispatchers.IO) {
        dao.getReadyForCollection(FirestoreWriteOpEntity.COLLECTION_AUDIT_LOGS, now, limit).mapNotNull { entity ->
            decodeAuditLog(entity.payloadJson)?.let { entity to it }
        }
    }

    suspend fun getReadyGateUserRoles(
        now: Long = System.currentTimeMillis(),
        limit: Int = 100
    ): List<PendingGateRoleEntry> = withContext(Dispatchers.IO) {
        dao.getReadyForCollection(FirestoreWriteOpEntity.COLLECTION_GATE_USER_ROLES, now, limit).mapNotNull { entity ->
            runCatching {
                val obj = JSONObject(entity.payloadJson)
                val username = obj.optString("username", entity.documentId).trim()
                val arr = obj.optJSONArray("roles") ?: JSONArray()
                val roles = buildSet {
                    for (i in 0 until arr.length()) {
                        val role = arr.optString(i, "")
                        if (role.isNotBlank()) add(role)
                    }
                }
                PendingGateRoleEntry(
                    opKey = entity.opKey,
                    revisionId = entity.revisionId,
                    username = username,
                    roles = roles,
                    retryCount = entity.retryCount
                )
            }.getOrNull()
        }
    }

    suspend fun markConfirmed(confirmed: List<Pair<String, String>>) = withContext(Dispatchers.IO) {
        if (confirmed.isNotEmpty()) {
            dao.deleteConfirmedRevisions(confirmed)
        }
    }

    suspend fun markBatchFailed(
        ops: List<FirestoreWriteOpEntity>,
        errorMessage: String
    ) = withContext(Dispatchers.IO) {
        if (ops.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        val failures = ops.map { op ->
            Triple(op.opKey, op.revisionId, computeNextRetryAt(now, op.retryCount))
        }
        dao.markBatchFailed(failures, errorMessage)
    }

    suspend fun markSingleFailed(
        opKey: String,
        revisionId: String,
        currentRetryCount: Int,
        errorMessage: String
    ) = withContext(Dispatchers.IO) {
        val nextRetry = computeNextRetryAt(System.currentTimeMillis(), currentRetryCount)
        dao.markFailedIfRevisionMatches(opKey, revisionId, errorMessage.take(300), nextRetry)
    }

    suspend fun resetBackoffForReconnect() = withContext(Dispatchers.IO) {
        dao.resetBackoffForReconnect()
    }

    suspend fun resetCollectionBackoffForReconnect(collection: String) = withContext(Dispatchers.IO) {
        dao.resetCollectionBackoffForReconnect(collection)
    }

    fun decodePackagePayload(json: String): PackageModel? = decodePackage(json)

    private fun computeNextRetryAt(nowMs: Long, currentRetryCount: Int): Long {
        val backoffDelaysMs = longArrayOf(2_000L, 5_000L, 15_000L, 30_000L, 60_000L)
        val delayMs = backoffDelaysMs[minOf(currentRetryCount.coerceAtLeast(0), backoffDelaysMs.lastIndex)]
        return nowMs + delayMs
    }

    private fun encodePackage(pkg: PackageModel): String = JSONObject().apply {
        put("id", pkg.id)
        put("awb", pkg.awb)
        if (pkg.colli != null) put("colli", pkg.colli) else put("colli", JSONObject.NULL)
        if (pkg.weight != null) put("weight", pkg.weight) else put("weight", JSONObject.NULL)
        put("scanned", pkg.scanned)
        put("status", pkg.status)
        put("dest", pkg.dest)
        put("dateIn", pkg.dateIn)
        if (pkg.historyTime != null) put("historyTime", pkg.historyTime) else put("historyTime", JSONObject.NULL)
        put("source", pkg.source)
        put("colliSource", pkg.colliSource)
        put("weightSource", pkg.weightSource)
    }.toString()

    private fun decodePackage(raw: String): PackageModel? {
        if (raw.isBlank()) return null
        return try {
            val item = JSONObject(raw)
            PackageModel(
                id = item.optString("id", ""),
                awb = item.optString("awb", ""),
                colli = if (item.has("colli") && !item.isNull("colli")) item.optInt("colli") else null,
                weight = if (item.has("weight") && !item.isNull("weight")) item.optDouble("weight") else null,
                scanned = item.optInt("scanned", 0),
                status = item.optString("status", "ZOSTAJE"),
                dest = item.optString("dest", "BRAK"),
                dateIn = item.optString("dateIn", ""),
                historyTime = if (item.has("historyTime") && !item.isNull("historyTime")) item.optString("historyTime") else null,
                source = item.optString("source", "MANUAL"),
                colliSource = item.optString("colliSource", "NONE"),
                weightSource = item.optString("weightSource", "NONE")
            )
        } catch (error: Exception) {
            Log.e("RoomSyncQueue", "Nie udało się zdekodować PackageModel", error)
            null
        }
    }

    private fun encodeAuditLog(entry: WarehouseLogEntry): String = JSONObject().apply {
        put("id", entry.id)
        put("timestamp", entry.timestamp)
        put("type", entry.type)
        put("message", entry.message)
        put("details", entry.details)
        put("user", entry.user)
    }.toString()

    private fun decodeAuditLog(raw: String): WarehouseLogEntry? {
        if (raw.isBlank()) return null
        return try {
            val obj = JSONObject(raw)
            WarehouseLogEntry(
                id = obj.optString("id", ""),
                timestamp = obj.optString("timestamp", ""),
                type = obj.optString("type", "SCAN"),
                message = obj.optString("message", ""),
                details = obj.optString("details", ""),
                user = obj.optString("user", "MAG-01")
            )
        } catch (error: Exception) {
            Log.e("RoomSyncQueue", "Nie udało się zdekodować WarehouseLogEntry", error)
            null
        }
    }

    private fun encodeAtypicalRecord(record: AtypicalRecord): String = JSONObject().apply {
        put("id", record.id)
        put("documentGroupId", record.documentGroupId)
        put("documentNumber", record.documentNumber)
        put("documentType", record.documentType)
        put("carrierSide", record.carrierSide)
        put("packageIndex", record.packageIndex)
        put("packageTotal", record.packageTotal)
        put("status", record.status)
        put("notes", record.notes)
        put("photoUri", record.photoUri)
        put("createdAt", record.createdAt)
        put("updatedAt", record.updatedAt)
        put("createdBy", record.createdBy)
    }.toString()

    private fun decodeAtypicalRecord(raw: String): AtypicalRecord? {
        if (raw.isBlank()) return null
        return try {
            val obj = JSONObject(raw)
            AtypicalRecord(
                id = obj.optString("id", ""),
                documentGroupId = obj.optString("documentGroupId", ""),
                documentNumber = obj.optString("documentNumber", ""),
                documentType = obj.optString("documentType", "T1"),
                carrierSide = obj.optString("carrierSide", "DHL"),
                packageIndex = obj.optInt("packageIndex", 1).coerceAtLeast(1),
                packageTotal = obj.optInt("packageTotal", 1).coerceAtLeast(1),
                status = obj.optString("status", "W MAGAZYNIE"),
                notes = obj.optString("notes", ""),
                photoUri = obj.optString("photoUri", ""),
                createdAt = obj.optLong("createdAt", 0L),
                updatedAt = obj.optLong("updatedAt", 0L),
                createdBy = obj.optString("createdBy", "")
            )
        } catch (error: Exception) {
            Log.e("RoomSyncQueue", "Nie udało się zdekodować AtypicalRecord", error)
            null
        }
    }
}
