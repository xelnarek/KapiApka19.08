package com.example.data.sync

import android.content.Context
import androidx.annotation.Keep
import com.example.data.AtypicalPendingOperation
import com.example.data.AtypicalRecord
import com.example.data.AtypicalRepository
import com.example.data.PackageModel
import com.example.data.PendingPackageOverlay
import com.example.data.WarehouseLogEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.json.JSONArray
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
    val nextAttemptAtMs: Long = 0L,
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
    val roles: Set<String> = emptySet(),
    val opKey: String = UUID.randomUUID().toString(),
    val revisionId: String = UUID.randomUUID().toString(),
    val retryCount: Int = 0,
    val nextAttemptAtMs: Long = 0L
)

class RoomFirestoreSyncQueueRepository(private val context: Context?) {
    private val jsonCodec = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val prefs = context?.applicationContext?.getSharedPreferences("dta_durable_sync_queue_v2", Context.MODE_PRIVATE)

    private val _packagesPendingCount = MutableStateFlow(0)
    val packagesPendingCount: StateFlow<Int> = _packagesPendingCount.asStateFlow()

    private val _atypicalPendingCount = MutableStateFlow(0)
    val atypicalPendingCount: StateFlow<Int> = _atypicalPendingCount.asStateFlow()

    private val packageOps = mutableListOf<FirestoreWriteOpEntity>()
    private val auditLogOps = mutableListOf<Pair<FirestoreWriteOpEntity, WarehouseLogEntry>>()
    private val roleOps = mutableListOf<GateUserRoleOp>()
    private val atypicalOps = mutableListOf<Pair<FirestoreWriteOpEntity, AtypicalPendingOperation>>()

    init {
        loadFromPrefs()
    }

    @Synchronized
    private fun loadFromPrefs() {
        val p = prefs ?: return
        runCatching {
            val rawPkg = p.getString(KEY_PACKAGE_OPS, null)
            if (!rawPkg.isNullOrBlank()) {
                val arr = JSONArray(rawPkg)
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    packageOps.add(
                        FirestoreWriteOpEntity(
                            opKey = o.optString("opKey"),
                            revisionId = o.optString("revisionId"),
                            collection = o.optString("collection", FirestoreWriteOpEntity.COLLECTION_PACKAGES),
                            operationType = o.optString("operationType", FirestoreWriteOpEntity.OP_UPSERT),
                            documentId = o.optString("documentId"),
                            entityType = o.optString("entityType", "PACKAGE"),
                            entityId = o.optString("entityId"),
                            payloadJson = o.optString("payloadJson"),
                            retryCount = o.optInt("retryCount", 0),
                            nextAttemptAtMs = o.optLong("nextAttemptAtMs", 0L),
                            lastError = o.optString("lastError").ifBlank { null },
                            createdAt = o.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                }
            }
        }
        runCatching {
            val rawAudit = p.getString(KEY_AUDIT_OPS, null)
            if (!rawAudit.isNullOrBlank()) {
                val arr = JSONArray(rawAudit)
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val entryObj = o.optJSONObject("entry") ?: continue
                    val entity = FirestoreWriteOpEntity(
                        opKey = o.optString("opKey"),
                        revisionId = o.optString("revisionId"),
                        collection = FirestoreWriteOpEntity.COLLECTION_AUDIT_LOGS,
                        operationType = FirestoreWriteOpEntity.OP_UPSERT,
                        documentId = entryObj.optString("id"),
                        entityType = "AUDIT_LOG",
                        entityId = entryObj.optString("id"),
                        retryCount = o.optInt("retryCount", 0),
                        nextAttemptAtMs = o.optLong("nextAttemptAtMs", 0L)
                    )
                    val entry = WarehouseLogEntry(
                        id = entryObj.optString("id"),
                        timestamp = entryObj.optString("timestamp"),
                        type = entryObj.optString("type"),
                        message = entryObj.optString("message"),
                        details = entryObj.optString("details"),
                        user = entryObj.optString("user"),
                        action = entryObj.optString("action"),
                        userEmail = entryObj.optString("userEmail")
                    )
                    auditLogOps.add(entity to entry)
                }
            }
        }
        runCatching {
            val rawRoles = p.getString(KEY_ROLE_OPS, null)
            if (!rawRoles.isNullOrBlank()) {
                val arr = JSONArray(rawRoles)
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val rolesArr = o.optJSONArray("roles") ?: JSONArray()
                    val rolesSet = buildSet {
                        for (j in 0 until rolesArr.length()) {
                            rolesArr.optString(j).takeIf { it.isNotBlank() }?.let(::add)
                        }
                    }
                    roleOps.add(
                        GateUserRoleOp(
                            username = o.optString("username"),
                            roles = rolesSet,
                            opKey = o.optString("opKey"),
                            revisionId = o.optString("revisionId"),
                            retryCount = o.optInt("retryCount", 0),
                            nextAttemptAtMs = o.optLong("nextAttemptAtMs", 0L)
                        )
                    )
                }
            }
        }
        runCatching {
            val rawAtypical = p.getString(KEY_ATYPICAL_OPS, null)
            if (!rawAtypical.isNullOrBlank()) {
                val arr = JSONArray(rawAtypical)
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val opJson = o.optString("opJson")
                    val decodedOp = runCatching { jsonCodec.decodeFromString<AtypicalPendingOperation>(opJson) }.getOrNull() ?: continue
                    val entity = FirestoreWriteOpEntity(
                        opKey = o.optString("opKey"),
                        revisionId = o.optString("revisionId"),
                        collection = FirestoreWriteOpEntity.COLLECTION_ATYPICAL,
                        operationType = decodedOp.kind,
                        documentId = decodedOp.recordId,
                        entityType = "ATYPICAL",
                        entityId = decodedOp.recordId,
                        retryCount = o.optInt("retryCount", 0),
                        nextAttemptAtMs = o.optLong("nextAttemptAtMs", 0L)
                    )
                    atypicalOps.add(entity to decodedOp)
                }
            }
        }
        _packagesPendingCount.value = packageOps.size
        _atypicalPendingCount.value = atypicalOps.size
    }

    @Synchronized
    private fun persistPackages() {
        val p = prefs ?: return
        val arr = JSONArray()
        packageOps.forEach { op ->
            arr.put(JSONObject().apply {
                put("opKey", op.opKey)
                put("revisionId", op.revisionId)
                put("collection", op.collection)
                put("operationType", op.operationType)
                put("documentId", op.documentId)
                put("entityType", op.entityType)
                put("entityId", op.entityId)
                put("payloadJson", op.payloadJson)
                put("retryCount", op.retryCount)
                put("nextAttemptAtMs", op.nextAttemptAtMs)
                put("lastError", op.lastError ?: "")
                put("createdAt", op.createdAt)
            })
        }
        p.edit().putString(KEY_PACKAGE_OPS, arr.toString()).commit()
    }

    @Synchronized
    private fun persistAuditLogs() {
        val p = prefs ?: return
        val arr = JSONArray()
        auditLogOps.forEach { (entity, entry) ->
            arr.put(JSONObject().apply {
                put("opKey", entity.opKey)
                put("revisionId", entity.revisionId)
                put("retryCount", entity.retryCount)
                put("nextAttemptAtMs", entity.nextAttemptAtMs)
                put("entry", JSONObject().apply {
                    put("id", entry.id)
                    put("timestamp", entry.timestamp)
                    put("type", entry.type)
                    put("message", entry.message)
                    put("details", entry.details)
                    put("user", entry.user)
                    put("action", entry.action)
                    put("userEmail", entry.userEmail)
                })
            })
        }
        p.edit().putString(KEY_AUDIT_OPS, arr.toString()).commit()
    }

    @Synchronized
    private fun persistRoles() {
        val p = prefs ?: return
        val arr = JSONArray()
        roleOps.forEach { op ->
            arr.put(JSONObject().apply {
                put("username", op.username)
                put("roles", JSONArray(op.roles.sorted()))
                put("opKey", op.opKey)
                put("revisionId", op.revisionId)
                put("retryCount", op.retryCount)
                put("nextAttemptAtMs", op.nextAttemptAtMs)
            })
        }
        p.edit().putString(KEY_ROLE_OPS, arr.toString()).commit()
    }

    @Synchronized
    private fun persistAtypical() {
        val p = prefs ?: return
        val arr = JSONArray()
        atypicalOps.forEach { (entity, op) ->
            arr.put(JSONObject().apply {
                put("opKey", entity.opKey)
                put("revisionId", entity.revisionId)
                put("retryCount", entity.retryCount)
                put("nextAttemptAtMs", entity.nextAttemptAtMs)
                put("opJson", jsonCodec.encodeToString(op))
            })
        }
        p.edit().putString(KEY_ATYPICAL_OPS, arr.toString()).commit()
    }

    @Synchronized
    fun resetBackoffForReconnect() {
        for (i in packageOps.indices) {
            packageOps[i] = packageOps[i].copy(nextAttemptAtMs = 0L)
        }
        for (i in auditLogOps.indices) {
            val (ent, entry) = auditLogOps[i]
            auditLogOps[i] = ent.copy(nextAttemptAtMs = 0L) to entry
        }
        for (i in roleOps.indices) {
            roleOps[i] = roleOps[i].copy(nextAttemptAtMs = 0L)
        }
        for (i in atypicalOps.indices) {
            val (ent, op) = atypicalOps[i]
            atypicalOps[i] = ent.copy(nextAttemptAtMs = 0L) to op
        }
        persistPackages()
        persistAuditLogs()
        persistRoles()
        persistAtypical()
    }

    @Synchronized
    fun resetCollectionBackoffForReconnect(collection: String) {
        when (collection) {
            FirestoreWriteOpEntity.COLLECTION_PACKAGES -> {
                for (i in packageOps.indices) packageOps[i] = packageOps[i].copy(nextAttemptAtMs = 0L)
                persistPackages()
            }
            FirestoreWriteOpEntity.COLLECTION_AUDIT_LOGS -> {
                for (i in auditLogOps.indices) auditLogOps[i] = auditLogOps[i].first.copy(nextAttemptAtMs = 0L) to auditLogOps[i].second
                persistAuditLogs()
            }
            FirestoreWriteOpEntity.COLLECTION_USER_ROLES -> {
                for (i in roleOps.indices) roleOps[i] = roleOps[i].copy(nextAttemptAtMs = 0L)
                persistRoles()
            }
            FirestoreWriteOpEntity.COLLECTION_ATYPICAL -> {
                for (i in atypicalOps.indices) atypicalOps[i] = atypicalOps[i].first.copy(nextAttemptAtMs = 0L) to atypicalOps[i].second
                persistAtypical()
            }
        }
    }

    @Synchronized
    fun getReadyAuditLogs(): List<Pair<FirestoreWriteOpEntity, WarehouseLogEntry>> {
        val now = System.currentTimeMillis()
        return auditLogOps.filter { it.first.nextAttemptAtMs <= now }
    }

    @Synchronized
    fun getReadyGateUserRoles(): List<GateUserRoleOp> {
        val now = System.currentTimeMillis()
        return roleOps.filter { it.nextAttemptAtMs <= now }
    }

    @Synchronized
    fun enqueueGateUserRole(username: String, roles: Set<String>, presenceId: String) {
        val cleanName = username.trim()
        if (cleanName.isBlank()) return
        roleOps.removeAll { it.username.equals(cleanName, ignoreCase = true) }
        roleOps.add(
            GateUserRoleOp(
                username = cleanName,
                roles = roles.toSet(),
                opKey = "role_${cleanName.lowercase()}",
                revisionId = UUID.randomUUID().toString()
            )
        )
        persistRoles()
    }

    @Synchronized
    fun markConfirmed(pairs: List<Pair<String, String>>) {
        val byKey = pairs.toMap()
        if (packageOps.removeAll { byKey[it.opKey] == it.revisionId }) {
            _packagesPendingCount.value = packageOps.size
            persistPackages()
        }
        if (auditLogOps.removeAll { byKey[it.first.opKey] == it.first.revisionId }) {
            persistAuditLogs()
        }
        if (roleOps.removeAll { byKey[it.opKey] == it.revisionId }) {
            persistRoles()
        }
        if (atypicalOps.removeAll { byKey[it.first.opKey] == it.first.revisionId }) {
            _atypicalPendingCount.value = atypicalOps.size
            persistAtypical()
        }
    }

    @Synchronized
    fun markBatchFailed(ops: List<FirestoreWriteOpEntity>, reason: String) {
        val now = System.currentTimeMillis()
        val ids = ops.associateBy { it.opKey }
        var changedPkg = false
        for (i in packageOps.indices) {
            val cur = packageOps[i]
            if (cur.opKey in ids) {
                val nextRetry = cur.retryCount + 1
                val delayMs = minOf(60_000L, 2_000L shl nextRetry.coerceAtMost(5))
                packageOps[i] = cur.copy(retryCount = nextRetry, nextAttemptAtMs = now + delayMs, lastError = reason)
                changedPkg = true
            }
        }
        if (changedPkg) persistPackages()

        var changedAtyp = false
        for (i in atypicalOps.indices) {
            val (cur, payload) = atypicalOps[i]
            if (cur.opKey in ids) {
                val nextRetry = cur.retryCount + 1
                val delayMs = minOf(60_000L, 2_000L shl nextRetry.coerceAtMost(5))
                atypicalOps[i] = cur.copy(retryCount = nextRetry, nextAttemptAtMs = now + delayMs, lastError = reason) to payload
                changedAtyp = true
            }
        }
        if (changedAtyp) persistAtypical()
    }

    @Synchronized
    fun markSingleFailed(opKey: String, revisionId: String, retryCount: Int, reason: String) {
        val now = System.currentTimeMillis()
        val delayMs = minOf(60_000L, 2_000L shl (retryCount + 1).coerceAtMost(5))
        var changedAudit = false
        for (i in auditLogOps.indices) {
            val (cur, entry) = auditLogOps[i]
            if (cur.opKey == opKey && cur.revisionId == revisionId) {
                auditLogOps[i] = cur.copy(retryCount = cur.retryCount + 1, nextAttemptAtMs = now + delayMs, lastError = reason) to entry
                changedAudit = true
            }
        }
        if (changedAudit) persistAuditLogs()

        var changedRoles = false
        for (i in roleOps.indices) {
            val cur = roleOps[i]
            if (cur.opKey == opKey && cur.revisionId == revisionId) {
                roleOps[i] = cur.copy(retryCount = cur.retryCount + 1, nextAttemptAtMs = now + delayMs)
                changedRoles = true
            }
        }
        if (changedRoles) persistRoles()
    }

    @Synchronized
    fun enqueueAuditLog(entry: WarehouseLogEntry, presenceId: String) {
        val op = FirestoreWriteOpEntity(
            collection = FirestoreWriteOpEntity.COLLECTION_AUDIT_LOGS,
            operationType = FirestoreWriteOpEntity.OP_UPSERT,
            documentId = entry.id,
            entityType = "AUDIT_LOG",
            entityId = entry.id
        )
        auditLogOps.add(op to entry)
        if (auditLogOps.size > 300) {
            auditLogOps.removeAt(0)
        }
        persistAuditLogs()
    }

    @Synchronized
    fun getReadyPackageOperations(): List<FirestoreWriteOpEntity> {
        val now = System.currentTimeMillis()
        return packageOps.filter { it.nextAttemptAtMs <= now }
    }

    @Synchronized
    fun getAllPackageOperations(): List<FirestoreWriteOpEntity> = packageOps.toList()

    @Synchronized
    fun getPendingPackageOverlay(): PendingPackageOverlay {
        var clearPending = false
        val upserts = linkedMapOf<String, PackageModel>()
        val deletes = linkedSetOf<String>()
        packageOps.forEach { op ->
            when (op.operationType) {
                FirestoreWriteOpEntity.OP_CLEAR_COLLECTION -> {
                    clearPending = true
                    upserts.clear()
                    deletes.clear()
                }
                FirestoreWriteOpEntity.OP_UPSERT -> {
                    decodePackagePayload(op.payloadJson)?.let { pkg ->
                        upserts[pkg.id] = pkg
                        deletes.remove(pkg.id)
                    }
                }
                FirestoreWriteOpEntity.OP_DELETE -> {
                    deletes.add(op.documentId)
                    upserts.remove(op.documentId)
                }
            }
        }
        return PendingPackageOverlay(
            clearAllPending = clearPending,
            upserts = upserts,
            deletes = deletes
        )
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

    @Synchronized
    fun enqueuePackageUpsert(pkg: PackageModel, presenceId: String) {
        val op = FirestoreWriteOpEntity(
            opKey = "pkg_${pkg.id}",
            revisionId = UUID.randomUUID().toString(),
            collection = FirestoreWriteOpEntity.COLLECTION_PACKAGES,
            operationType = FirestoreWriteOpEntity.OP_UPSERT,
            documentId = pkg.id,
            entityType = "PACKAGE",
            entityId = pkg.id,
            payloadJson = encodePackage(pkg)
        )
        packageOps.removeAll { it.documentId == pkg.id }
        packageOps.add(op)
        _packagesPendingCount.value = packageOps.size
        persistPackages()
    }

    @Synchronized
    fun enqueuePackageUpserts(packages: List<PackageModel>, presenceId: String) {
        if (packages.isEmpty()) return
        packages.forEach { pkg ->
            val op = FirestoreWriteOpEntity(
                opKey = "pkg_${pkg.id}",
                revisionId = UUID.randomUUID().toString(),
                collection = FirestoreWriteOpEntity.COLLECTION_PACKAGES,
                operationType = FirestoreWriteOpEntity.OP_UPSERT,
                documentId = pkg.id,
                entityType = "PACKAGE",
                entityId = pkg.id,
                payloadJson = encodePackage(pkg)
            )
            packageOps.removeAll { it.documentId == pkg.id }
            packageOps.add(op)
        }
        _packagesPendingCount.value = packageOps.size
        persistPackages()
    }

    @Synchronized
    fun enqueuePackageDelete(id: String, presenceId: String) {
        val op = FirestoreWriteOpEntity(
            opKey = "pkg_$id",
            revisionId = UUID.randomUUID().toString(),
            collection = FirestoreWriteOpEntity.COLLECTION_PACKAGES,
            operationType = FirestoreWriteOpEntity.OP_DELETE,
            documentId = id,
            entityType = "PACKAGE",
            entityId = id
        )
        packageOps.removeAll { it.documentId == id }
        packageOps.add(op)
        _packagesPendingCount.value = packageOps.size
        persistPackages()
    }

    @Synchronized
    fun enqueueClearPackages(presenceId: String) {
        val op = FirestoreWriteOpEntity(
            opKey = "pkg_clear_all",
            revisionId = UUID.randomUUID().toString(),
            collection = FirestoreWriteOpEntity.COLLECTION_PACKAGES,
            operationType = FirestoreWriteOpEntity.OP_CLEAR_COLLECTION,
            documentId = "ALL",
            entityType = "COLLECTION",
            entityId = "ALL"
        )
        packageOps.clear()
        packageOps.add(op)
        _packagesPendingCount.value = packageOps.size
        persistPackages()
    }

    @Synchronized
    fun migrateLegacyAtypicalPendingIfEmpty(legacy: List<AtypicalPendingOperation>) {
        if (atypicalOps.isEmpty() && legacy.isNotEmpty()) {
            legacy.forEach { op ->
                val entity = FirestoreWriteOpEntity(
                    opKey = "t1_${op.recordId}",
                    revisionId = UUID.randomUUID().toString(),
                    collection = FirestoreWriteOpEntity.COLLECTION_ATYPICAL,
                    operationType = op.kind,
                    documentId = op.recordId,
                    entityType = "ATYPICAL",
                    entityId = op.recordId
                )
                atypicalOps.add(entity to op)
            }
            _atypicalPendingCount.value = atypicalOps.size
            persistAtypical()
        }
    }

    @Synchronized
    fun getAllAtypicalOperations(): List<Pair<FirestoreWriteOpEntity, AtypicalPendingOperation>> = atypicalOps.toList()

    @Synchronized
    fun getReadyAtypicalOperations(): List<Pair<FirestoreWriteOpEntity, AtypicalPendingOperation>> {
        val now = System.currentTimeMillis()
        return atypicalOps.filter { it.first.nextAttemptAtMs <= now }
    }

    @Synchronized
    fun enqueueAtypicalOperation(op: AtypicalPendingOperation, presenceId: String = "") {
        val entity = FirestoreWriteOpEntity(
            opKey = "t1_${op.recordId}",
            revisionId = UUID.randomUUID().toString(),
            collection = FirestoreWriteOpEntity.COLLECTION_ATYPICAL,
            operationType = op.kind,
            documentId = op.recordId,
            entityType = "ATYPICAL",
            entityId = op.recordId
        )
        atypicalOps.removeAll { it.second.recordId == op.recordId }
        atypicalOps.add(entity to op)
        _atypicalPendingCount.value = atypicalOps.size
        persistAtypical()
    }

    @Synchronized
    fun enqueueAtypicalDelete(recordId: String) {
        if (recordId.isBlank()) return
        enqueueAtypicalOperation(
            AtypicalPendingOperation(
                id = recordId,
                operationType = AtypicalRepository.OP_DELETE,
                recordId = recordId,
                kind = AtypicalRepository.OP_DELETE,
                record = null
            )
        )
    }

    @Synchronized
    fun enqueueAtypicalUpserts(records: List<AtypicalRecord>) {
        records.forEach { record ->
            enqueueAtypicalOperation(
                AtypicalPendingOperation(
                    id = record.id,
                    operationType = AtypicalRepository.OP_UPSERT,
                    recordId = record.id,
                    kind = AtypicalRepository.OP_UPSERT,
                    record = record
                )
            )
        }
    }

    companion object {
        private const val KEY_PACKAGE_OPS = "pkg_ops_v2"
        private const val KEY_AUDIT_OPS = "audit_ops_v2"
        private const val KEY_ROLE_OPS = "role_ops_v2"
        private const val KEY_ATYPICAL_OPS = "atypical_ops_v2"
    }
}
