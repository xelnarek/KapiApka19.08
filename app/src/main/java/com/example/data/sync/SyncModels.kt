package com.example.data.sync

import android.content.Context
import androidx.annotation.Keep
import com.example.data.AtypicalPendingOperation
import com.example.data.AtypicalRecord
import com.example.data.PackageModel
import com.example.data.WarehouseLogEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.util.UUID

@Keep
data class FirestoreWriteOpEntity(
    val opKey: String = UUID.randomUUID().toString(),
    val revisionId: String = UUID.randomUUID().toString(),
    val collection: String = "",
    val operationType: String = OP_UPSERT,
    val documentId: String = "",
    val entityType: String = "",
    val entityId: String = documentId,
    val payloadJson: String = "",
    val retryCount: Int = 0,
    val lastError: String? = null,
    val createdAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val OP_CLEAR_COLLECTION = "CLEAR_COLLECTION"
        const val OP_UPSERT = "UPSERT"
        const val OP_DELETE = "DELETE"
        const val COLLECTION_ATYPICAL = "atypical_records"
        const val COLLECTION_PACKAGES = "packages"
        const val COLLECTION_AUDIT_LOGS = "audit_logs"
        const val COLLECTION_USER_ROLES = "user_roles"
    }
}

data class GateUserRoleOp(
    val username: String = "",
    val roles: List<String> = emptyList(),
    val opKey: String = UUID.randomUUID().toString(),
    val revisionId: String = UUID.randomUUID().toString(),
    val retryCount: Int = 0
)

class RoomFirestoreSyncQueueRepository(private val context: Context?) {
    private val _packagesPendingCount = MutableStateFlow(0)
    val packagesPendingCount: StateFlow<Int> = _packagesPendingCount.asStateFlow()

    private val _atypicalPendingCount = MutableStateFlow(0)
    val atypicalPendingCount: StateFlow<Int> = _atypicalPendingCount.asStateFlow()

    private val packageOps = mutableListOf<FirestoreWriteOpEntity>()
    private val auditLogOps = mutableListOf<Pair<FirestoreWriteOpEntity, WarehouseLogEntry>>()
    private val roleOps = mutableListOf<GateUserRoleOp>()
    private val atypicalOps = mutableListOf<Pair<FirestoreWriteOpEntity, AtypicalPendingOperation>>()

    fun resetCollectionBackoffForReconnect(collection: String) {}

    fun getReadyAuditLogs(): List<Pair<FirestoreWriteOpEntity, WarehouseLogEntry>> = synchronized(auditLogOps) {
        auditLogOps.toList()
    }

    fun getReadyGateUserRoles(): List<GateUserRoleOp> = synchronized(roleOps) {
        roleOps.toList()
    }

    fun markConfirmed(pairs: List<Pair<String, String>>) {
        val keys = pairs.map { it.first }.toSet()
        synchronized(packageOps) {
            packageOps.removeAll { it.opKey in keys }
            _packagesPendingCount.value = packageOps.size
        }
        synchronized(auditLogOps) {
            auditLogOps.removeAll { it.first.opKey in keys }
        }
        synchronized(roleOps) {
            roleOps.removeAll { it.opKey in keys }
        }
        synchronized(atypicalOps) {
            atypicalOps.removeAll { it.first.opKey in keys }
            _atypicalPendingCount.value = atypicalOps.size
        }
    }

    fun markBatchFailed(ops: List<FirestoreWriteOpEntity>, reason: String) {}

    fun markSingleFailed(opKey: String, revisionId: String, retryCount: Int, reason: String) {}

    fun enqueueAuditLog(entry: WarehouseLogEntry, presenceId: String) {
        val op = FirestoreWriteOpEntity(
            collection = FirestoreWriteOpEntity.COLLECTION_AUDIT_LOGS,
            operationType = FirestoreWriteOpEntity.OP_UPSERT,
            documentId = entry.id,
            entityType = "AUDIT_LOG",
            entityId = entry.id
        )
        synchronized(auditLogOps) {
            auditLogOps.add(op to entry)
        }
    }

    fun getReadyPackageOperations(): List<FirestoreWriteOpEntity> = synchronized(packageOps) {
        packageOps.toList()
    }

    fun getAllPackageOperations(): List<FirestoreWriteOpEntity> = synchronized(packageOps) {
        packageOps.toList()
    }

    fun decodePackagePayload(json: String): PackageModel? {
        if (json.isBlank()) return null
        return try {
            val obj = JSONObject(json)
            PackageModel(
                id = obj.optString("id", ""),
                awb = obj.optString("awb", ""),
                colli = if (obj.has("colli") && !obj.isNull("colli")) obj.optInt("colli") else null,
                weight = if (obj.has("weight") && !obj.isNull("weight")) obj.optDouble("weight") else null,
                scanned = obj.optInt("scanned", 0),
                status = obj.optString("status", "ZOSTAJE"),
                dest = obj.optString("dest", "BRAK"),
                dateIn = obj.optString("dateIn", ""),
                historyTime = if (obj.has("historyTime") && !obj.isNull("historyTime")) obj.optString("historyTime") else null,
                source = obj.optString("source", "MANUAL"),
                colliSource = obj.optString("colliSource", "NONE"),
                weightSource = obj.optString("weightSource", "NONE")
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun encodePackage(pkg: PackageModel): String {
        val obj = JSONObject()
        obj.put("id", pkg.id)
        obj.put("awb", pkg.awb)
        obj.put("colli", pkg.colli ?: JSONObject.NULL)
        obj.put("weight", pkg.weight ?: JSONObject.NULL)
        obj.put("scanned", pkg.scanned)
        obj.put("status", pkg.status)
        obj.put("dest", pkg.dest)
        obj.put("dateIn", pkg.dateIn)
        obj.put("historyTime", pkg.historyTime ?: JSONObject.NULL)
        obj.put("source", pkg.source)
        obj.put("colliSource", pkg.colliSource)
        obj.put("weightSource", pkg.weightSource)
        return obj.toString()
    }

    fun enqueuePackageUpsert(pkg: PackageModel, presenceId: String) {
        val op = FirestoreWriteOpEntity(
            collection = FirestoreWriteOpEntity.COLLECTION_PACKAGES,
            operationType = FirestoreWriteOpEntity.OP_UPSERT,
            documentId = pkg.id,
            entityType = "PACKAGE",
            entityId = pkg.id,
            payloadJson = encodePackage(pkg)
        )
        synchronized(packageOps) {
            packageOps.removeAll { it.documentId == pkg.id }
            packageOps.add(op)
            _packagesPendingCount.value = packageOps.size
        }
    }

    fun enqueuePackageDelete(id: String, presenceId: String) {
        val op = FirestoreWriteOpEntity(
            collection = FirestoreWriteOpEntity.COLLECTION_PACKAGES,
            operationType = FirestoreWriteOpEntity.OP_DELETE,
            documentId = id,
            entityType = "PACKAGE",
            entityId = id
        )
        synchronized(packageOps) {
            packageOps.removeAll { it.documentId == id }
            packageOps.add(op)
            _packagesPendingCount.value = packageOps.size
        }
    }

    fun enqueueClearPackages(presenceId: String) {
        val op = FirestoreWriteOpEntity(
            collection = FirestoreWriteOpEntity.COLLECTION_PACKAGES,
            operationType = FirestoreWriteOpEntity.OP_CLEAR_COLLECTION,
            documentId = "ALL",
            entityType = "COLLECTION",
            entityId = "ALL"
        )
        synchronized(packageOps) {
            packageOps.clear()
            packageOps.add(op)
            _packagesPendingCount.value = packageOps.size
        }
    }

    fun migrateLegacyAtypicalPendingIfEmpty(legacy: List<AtypicalPendingOperation>) {
        synchronized(atypicalOps) {
            if (atypicalOps.isEmpty()) {
                legacy.forEach { op ->
                    val entity = FirestoreWriteOpEntity(
                        collection = FirestoreWriteOpEntity.COLLECTION_ATYPICAL,
                        operationType = op.kind,
                        documentId = op.recordId,
                        entityType = "ATYPICAL",
                        entityId = op.recordId
                    )
                    atypicalOps.add(entity to op)
                }
                _atypicalPendingCount.value = atypicalOps.size
            }
        }
    }

    fun getAllAtypicalOperations(): List<Pair<FirestoreWriteOpEntity, AtypicalPendingOperation>> = synchronized(atypicalOps) {
        atypicalOps.toList()
    }

    fun getReadyAtypicalOperations(): List<Pair<FirestoreWriteOpEntity, AtypicalPendingOperation>> = synchronized(atypicalOps) {
        atypicalOps.toList()
    }

    fun enqueueAtypicalOperation(op: AtypicalPendingOperation, presenceId: String) {
        val entity = FirestoreWriteOpEntity(
            collection = FirestoreWriteOpEntity.COLLECTION_ATYPICAL,
            operationType = op.kind,
            documentId = op.recordId,
            entityType = "ATYPICAL",
            entityId = op.recordId
        )
        synchronized(atypicalOps) {
            atypicalOps.removeAll { it.second.recordId == op.recordId }
            atypicalOps.add(entity to op)
            _atypicalPendingCount.value = atypicalOps.size
        }
    }
}
